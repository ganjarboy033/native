package com.nexoracloud.app.data.cloud

data class RemoteFile(
    val source: String,      // "gdrive" | "github"
    val id: String,          // Drive fileId / GitHub path
    val name: String,
    val folder: String,
    val sizeBytes: Long,
    val mime: String,
    val dateMs: Long,
    val extra: String = "",  // GitHub: blob sha
)

data class RepoEntry(val fullName: String, val isPrivate: Boolean, val defaultBranch: String)
