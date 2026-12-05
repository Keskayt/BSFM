package com.bsfm.filemanager

import android.os.RemoteException
import android.util.Base64
import java.io.File

class ShizukuFileAccessService : IFileAccessService.Stub() {
    override fun destroy() {
        System.exit(0)
    }

    override fun listFiles(path: String): MutableList<String> {
        val directory = File(path)
        if (!directory.isDirectory || !directory.canRead()) {
            throw RemoteException("Cannot read directory: $path")
        }
        return (directory.listFiles() ?: throw RemoteException("Directory listing failed: $path"))
            .map { file ->
                val prefix = if (file.isDirectory) "D:" else "F:"
                prefix + Base64.encodeToString(file.absolutePath.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }.toMutableList()
    }

    override fun isDirectory(path: String): Boolean = File(path).isDirectory

    override fun createDirectory(path: String): Boolean = File(path).mkdir()

    override fun deleteRecursively(path: String): Boolean {
        val target = File(path)
        if (target.absolutePath == "/" || target.absolutePath == "/storage/emulated/0") {
            throw RemoteException("Refusing to delete a storage root")
        }
        return target.deleteRecursively()
    }
}