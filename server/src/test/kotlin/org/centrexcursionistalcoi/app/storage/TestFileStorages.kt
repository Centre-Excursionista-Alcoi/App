package org.centrexcursionistalcoi.app.storage

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.setPosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir

class TestInMemoryFileStorage : FileStorageContractTest() {
    override fun createStorage(): FileStorage = InMemoryFileStorage()
}

class TestLocalFileStorage : FileStorageContractTest() {
    @TempDir
    lateinit var directory: Path

    override fun createStorage(): FileStorage = LocalFileStorage(directory.resolve("files"))

    @Test
    fun test_rejectsKeysOutsideTheDirectory() {
        for (key in listOf("../outside", "files/../../outside", "/absolute", "files//double", "", "files/./a")) {
            assertFailsWith<IllegalArgumentException>("Key \"$key\" must be rejected") {
                storage.put(key, byteArrayOf(1), "application/octet-stream")
            }
        }
        assertEquals(emptyList(), directory.listDirectoryEntries().filter { it.fileName.toString() != "files" })
    }

    @Test
    fun test_checkAvailable_notWritable() {
        val readOnly = directory.resolve("read-only").createDirectories()
        readOnly.setPosixFilePermissions(setOf(java.nio.file.attribute.PosixFilePermission.OWNER_READ, java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE))
        try {
            assertFailsWith<IllegalStateException> { LocalFileStorage(readOnly.resolve("files")).checkAvailable() }
        } finally {
            readOnly.setPosixFilePermissions(java.nio.file.attribute.PosixFilePermission.entries.toSet())
        }
    }
}
