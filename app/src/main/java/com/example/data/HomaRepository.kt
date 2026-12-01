package com.example.data

import com.example.core.model.AppSettings
import com.example.core.model.CapabilityState
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.Conversation
import com.example.core.model.Folder
import com.example.core.model.ModelConfig
import com.example.core.security.CryptoVault
import com.example.core.security.VaultState
import com.example.data.db.DbMappers.toDomain
import com.example.data.db.DbMappers.toEntity
import com.example.data.db.HomaDatabase
import com.example.data.prefs.SettingsDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class HomaRepository(
    private val db: HomaDatabase,
    private val settingsStore: SettingsDataStore,
    val vault: CryptoVault
) {
    val settingsFlow: Flow<AppSettings> = settingsStore.settingsFlow
    val vaultState: StateFlow<VaultState> = vault.vaultState

    val connectionsFlow: Flow<List<ConnectionConfig>> =
        db.connectionDao().observeAll().map { list -> list.map { it.toDomain() } }

    val modelsFlow: Flow<List<ModelConfig>> =
        db.modelDao().observeAll().map { list -> list.map { it.toDomain() } }

    val foldersFlow: Flow<List<Folder>> =
        db.folderDao().observeAll().map { list -> list.map { it.toDomain() } }

    val conversationsFlow: Flow<List<Conversation>> =
        db.conversationDao().observeAll().map { list -> list.map { it.toDomain() } }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        db.messageDao().observeByConversation(conversationId).map { list -> list.map { it.toDomain() } }

    fun searchConversations(query: String): Flow<List<Conversation>> =
        db.conversationDao().searchConversations(query).map { list -> list.map { it.toDomain() } }

    suspend fun getMessages(conversationId: String): List<ChatMessage> =
        db.messageDao().getByConversation(conversationId).map { it.toDomain() }

    suspend fun getConnectionById(id: String): ConnectionConfig? =
        db.connectionDao().getById(id)?.toDomain()

    suspend fun getAllConnections(): List<ConnectionConfig> =
        db.connectionDao().getAll().map { it.toDomain() }

    suspend fun getAllModels(): List<ModelConfig> =
        db.modelDao().getAll().map { it.toDomain() }

    suspend fun getModelById(id: String): ModelConfig? =
        db.modelDao().getAll().firstOrNull { it.id == id }?.toDomain()

    suspend fun getAllFolders(): List<Folder> =
        db.folderDao().getAll().map { it.toDomain() }

    suspend fun getAllConversations(): List<Conversation> =
        db.conversationDao().getAll().map { it.toDomain() }

    suspend fun getAllMessages(): List<ChatMessage> =
        db.messageDao().getAll().map { it.toDomain() }

    suspend fun saveConnection(connection: ConnectionConfig, plainApiKey: String? = null) {
        val encrypted = if (plainApiKey != null) {
            if (plainApiKey.isEmpty()) "" else vault.encryptApiKey(plainApiKey)
        } else {
            connection.encryptedApiKey
        }
        val now = System.currentTimeMillis()
        val updated = connection.copy(encryptedApiKey = encrypted, updatedAt = now)
        db.connectionDao().upsert(updated.toEntity())

        // Ensure default model ID exists in models table if non-blank
        val defaultModel = updated.defaultModelId.trim()
        if (defaultModel.isNotEmpty()) {
            val existingModels = db.modelDao().getByConnectionId(updated.id)
            if (existingModels.none { it.modelId == defaultModel }) {
                db.modelDao().upsert(
                    ModelConfig(
                        id = "${updated.id}::$defaultModel",
                        connectionId = updated.id,
                        modelId = defaultModel,
                        displayName = updated.defaultModelDisplayName.ifBlank { defaultModel },
                        streaming = CapabilityState.SUPPORTED,
                        isManuallyAdded = true
                    ).toEntity()
                )
            }
        }
    }

    suspend fun duplicateConnection(source: ConnectionConfig, suffixLabel: String): ConnectionConfig {
        val newId = UUID.randomUUID().toString()
        val copy = source.copy(
            id = newId,
            name = "${source.name} ($suffixLabel)",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        db.connectionDao().upsert(copy.toEntity())
        val models = db.modelDao().getByConnectionId(source.id)
        if (models.isNotEmpty()) {
            db.modelDao().upsertAll(
                models.map {
                    it.copy(
                        id = "${newId}::${it.modelId}",
                        connectionId = newId,
                        isDefault = false
                    )
                }
            )
        }
        return copy
    }

    suspend fun deleteConnection(connectionId: String) {
        db.connectionDao().deleteById(connectionId)
        val currentSettings = settingsStore.settingsFlow.first()
        if (currentSettings.defaultConnectionId == connectionId) {
            settingsStore.updateSettings {
                it.copy(defaultConnectionId = null, defaultModelId = null)
            }
        }
    }

    fun decryptConnectionKey(connection: ConnectionConfig): String =
        vault.decryptApiKey(connection.encryptedApiKey)

    suspend fun upsertModel(model: ModelConfig) {
        if (model.isDefault) {
            db.modelDao().clearDefaultFlag()
        }
        db.modelDao().upsert(model.toEntity())
    }

    suspend fun replaceDiscoveredModels(connectionId: String, discovered: List<ModelConfig>) {
        val existing = db.modelDao().getByConnectionId(connectionId).associateBy { it.modelId }
        db.modelDao().deleteDiscoveredForConnection(connectionId)
        val merged = discovered.map { item ->
            val prev = existing[item.modelId]
            if (prev != null) {
                item.copy(
                    id = prev.id,
                    isFavorite = prev.isFavorite,
                    isDefault = prev.isDefault,
                    lastUsedAt = prev.lastUsedAt,
                    isManuallyAdded = prev.isManuallyAdded,
                    vision = if (prev.visionId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.visionId) else item.vision,
                    fileInput = if (prev.fileInputId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.fileInputId) else item.fileInput,
                    streaming = if (prev.streamingId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.streamingId) else item.streaming,
                    toolCalling = if (prev.toolCallingId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.toolCallingId) else item.toolCalling,
                    reasoning = if (prev.reasoningId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.reasoningId) else item.reasoning,
                    audio = if (prev.audioId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.audioId) else item.audio,
                    temperatureSupport = if (prev.temperatureSupportId != CapabilityState.UNKNOWN.id) CapabilityState.fromId(prev.temperatureSupportId) else item.temperatureSupport
                ).toEntity()
            } else {
                item.toEntity()
            }
        }
        db.modelDao().upsertAll(merged)
    }

    suspend fun setDefaultModel(model: ModelConfig) {
        db.modelDao().clearDefaultFlag()
        db.modelDao().upsert(model.copy(isDefault = true).toEntity())
        settingsStore.updateSettings {
            it.copy(defaultConnectionId = model.connectionId, defaultModelId = model.modelId)
        }
    }

    suspend fun markModelUsed(connectionId: String, modelId: String) {
        val models = db.modelDao().getByConnectionId(connectionId)
        val match = models.firstOrNull { it.modelId == modelId }
        if (match != null) {
            db.modelDao().upsert(match.copy(lastUsedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteModel(modelId: String) {
        val deleted = db.modelDao().getAll().firstOrNull { it.id == modelId }
        db.modelDao().deleteById(modelId)
        if (deleted != null) {
            val currentSettings = settingsStore.settingsFlow.first()
            if (currentSettings.defaultConnectionId == deleted.connectionId &&
                currentSettings.defaultModelId == deleted.modelId
            ) {
                settingsStore.updateSettings { it.copy(defaultModelId = null) }
            }
        }
    }

    suspend fun upsertFolder(folder: Folder) {
        db.folderDao().upsert(folder.toEntity())
    }

    suspend fun deleteFolder(folderId: String) {
        db.conversationDao().clearFolder(folderId)
        db.folderDao().deleteById(folderId)
    }

    suspend fun getConversationById(id: String): Conversation? =
        db.conversationDao().getById(id)?.toDomain()

    suspend fun upsertConversation(conversation: Conversation) {
        db.conversationDao().upsert(conversation.toEntity())
    }

    suspend fun touchConversationUpdatedAt(conversationId: String, updatedAt: Long = System.currentTimeMillis()) {
        val existing = db.conversationDao().getById(conversationId) ?: return
        db.conversationDao().upsert(existing.copy(updatedAt = updatedAt))
    }

    suspend fun deleteConversation(conversationId: String) {
        db.conversationDao().deleteById(conversationId)
    }

    suspend fun upsertMessage(message: ChatMessage) {
        db.messageDao().upsert(message.toEntity())
    }

    suspend fun deleteMessage(messageId: String) {
        db.messageDao().deleteById(messageId)
    }

    suspend fun deleteMessagesFrom(conversationId: String, fromTimestamp: Long) {
        db.messageDao().deleteFromTimestamp(conversationId, fromTimestamp)
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.updateSettings(transform)
    }

    // Vault management with re-encryption of stored keys
    suspend fun syncVaultOnStartup(passphraseEnabled: Boolean) {
        vault.syncState(passphraseEnabled)
    }

    suspend fun enableVaultPassphrase(newPassphrase: String) {
        val connections = db.connectionDao().getAll()
        val (saltB64, verifier, reEncryptedMap) = withContext(Dispatchers.Default) {
            val decryptedKeys = connections.associate { it.id to vault.decryptApiKey(it.encryptedApiKey) }
            val (salt, ver) = vault.createPassphraseVerifier(newPassphrase)
            val reEncrypted = connections.associate { entity ->
                val plain = decryptedKeys[entity.id].orEmpty()
                entity.id to if (plain.isNotEmpty()) vault.encryptApiKey(plain) else ""
            }
            Triple(salt, ver, reEncrypted)
        }
        settingsStore.saveVaultCredentials(saltB64, verifier)
        connections.forEach { entity ->
            db.connectionDao().upsert(entity.copy(encryptedApiKey = reEncryptedMap[entity.id].orEmpty()))
        }
    }

    suspend fun unlockVault(passphrase: String): Boolean {
        val creds = settingsStore.getVaultCredentials() ?: return false
        return withContext(Dispatchers.Default) {
            vault.unlockWithPassphrase(passphrase, creds.first, creds.second)
        }
    }

    suspend fun removeVaultPassphrase(currentPassphrase: String): Boolean {
        if (!unlockVault(currentPassphrase)) return false
        val connections = db.connectionDao().getAll()
        val reEncryptedMap = withContext(Dispatchers.Default) {
            val decryptedKeys = connections.associate { it.id to vault.decryptApiKey(it.encryptedApiKey) }
            vault.syncState(passphraseEnabled = false)
            connections.associate { entity ->
                val plain = decryptedKeys[entity.id].orEmpty()
                entity.id to if (plain.isNotEmpty()) vault.encryptApiKey(plain) else ""
            }
        }
        settingsStore.clearVaultPassphrase()
        connections.forEach { entity ->
            db.connectionDao().upsert(entity.copy(encryptedApiKey = reEncryptedMap[entity.id].orEmpty()))
        }
        return true
    }

    suspend fun deleteAllApiKeys() {
        val connections = db.connectionDao().getAll()
        connections.forEach { entity ->
            db.connectionDao().upsert(entity.copy(encryptedApiKey = ""))
        }
    }

    suspend fun clearAllAppData() {
        db.messageDao().deleteAll()
        db.conversationDao().deleteAll()
        db.folderDao().deleteAll()
        db.modelDao().deleteAll()
        db.connectionDao().deleteAll()
        vault.syncState(passphraseEnabled = false)
        settingsStore.resetAll()
    }
}
