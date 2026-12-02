package dev.learninglab.media

import org.webrtc.RTCStats
import org.webrtc.RTCStatsReport

internal data class SelectedIcePath(
    val localType: String,
    val remoteType: String,
    val protocol: String,
    val pair: RTCStats,
) {
    val description: String
        get() = "$localType → $remoteType ($protocol)"
}

internal fun RTCStatsReport.selectedIcePath(): SelectedIcePath? {
    val entries = statsMap
    val pairId = entries.values.firstNotNullOfOrNull { stat ->
        if (stat.type == "transport") stat.members["selectedCandidatePairId"] as? String else null
    } ?: return null
    val pair = entries[pairId] ?: return null
    val local = entries[pair.members["localCandidateId"] as? String ?: return null] ?: return null
    val remote = entries[pair.members["remoteCandidateId"] as? String ?: return null] ?: return null
    return SelectedIcePath(
        local.members["candidateType"] as? String ?: "unknown",
        remote.members["candidateType"] as? String ?: "unknown",
        local.members["protocol"] as? String ?: "unknown",
        pair,
    )
}
