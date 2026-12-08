package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbolOrId: String = "",
    val name: String = "",
    val itemType: String = "IPO", // IPO, STOCK, INDEX
    val subtitle: String = "",
    val verdictOrChange: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedIpoVerdict(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ipoName: String = "",
    val overallVerdict: String = "",
    val score: Long = 0L,
    val listingGainVerdict: String = "",
    val listingGainRange: String = "",
    val longTermVerdict: String = "",
    val summary: String = "",
    val lotsPlanned: Long = 1L,
    val estimatedProfitText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CopilotThread(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val contextLabel: String = "",
    val modelUsed: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CopilotMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user", // user, assistant
    val content: String = "",
    val workflowType: String = "chat",
    @ServerTimestamp val createdAt: Timestamp? = null
)
