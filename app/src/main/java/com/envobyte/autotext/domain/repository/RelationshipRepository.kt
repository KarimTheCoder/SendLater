package com.envobyte.autotext.domain.repository

import com.envobyte.autotext.domain.model.Relationship
import com.envobyte.autotext.domain.model.RelationshipOverride
import kotlinx.coroutines.flow.Flow

interface RelationshipRepository {
    fun observeOverrides(): Flow<List<RelationshipOverride>>
    suspend fun getOverrides(): List<RelationshipOverride>
    suspend fun setOverride(personKey: String, relationship: Relationship?)
    suspend fun clearOverride(personKey: String)
    fun observeDismissedSuggestions(): Flow<Set<String>>
    suspend fun dismissSuggestion(suggestionKey: String)
    suspend fun clearDismissedSuggestion(suggestionKey: String)
}
