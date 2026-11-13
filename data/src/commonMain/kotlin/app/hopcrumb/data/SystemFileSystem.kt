package app.hopcrumb.data

import okio.FileSystem

/** `FileSystem.SYSTEM`, which okio does not expose to common metadata. */
internal expect val systemFileSystem: FileSystem
