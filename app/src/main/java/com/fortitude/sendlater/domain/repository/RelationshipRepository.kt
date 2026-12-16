package com.fortitude.sendlater.domain.repository

import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipOverride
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
