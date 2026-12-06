package com.vasilispngs.videoplayer.data

import android.net.Uri
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class LibraryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val library = Library(RuntimeEnvironment.getApplication())

    @Test
    fun `keeps videos in progress only on mounted drives`() {
        val mounted = Volume("USB", Uri.fromFile(File("/storage/1234-ABCD")))
        val here = Playback(Uri.fromFile(File("/storage/1234-ABCD/Movies/Dune.mkv")).toString(), 1)
        val unplugged = Playback(Uri.fromFile(File("/storage/5678-EF01/Dune.mkv")).toString(), 1)
        val similar = Playback(Uri.fromFile(File("/storage/1234-ABCDE/Dune.mkv")).toString(), 1)

        assertEquals(listOf(here), listOf(here, unplugged, similar).onMounted(listOf(mounted)))
    }

    @Test
    fun `separates missing files on readable mounted drives while ignoring unmounted drives`() = runTest {
        val drive = folder.newFolder("usb")
        val keptFile = File(drive, "Kept.mkv").apply { writeBytes(byteArrayOf(1)) }
        val deletedFile = File(drive, "Gone.mkv")
        val mounted = Volume("USB", Uri.fromFile(drive))
        val kept = Playback(Uri.fromFile(keptFile).toString(), 1)
        val deleted = Playback(Uri.fromFile(deletedFile).toString(), 1)
        val unmounted = Playback(Uri.fromFile(File("/storage/OFFLINE/Other.mkv")).toString(), 1)

        val (existing, missing) = listOf(kept, deleted, unmounted).partitionMountedExisting(listOf(mounted))

        assertEquals(listOf(kept), existing)
        assertEquals(listOf(deleted), missing)
    }

    @Test
    fun `sorts episode numbers as numbers`() {
        assertEquals(
            listOf("s01e01.mkv", "S01E02.mkv", "S01E10.mkv"),
            listOf("S01E10.mkv", "S01E02.mkv", "s01e01.mkv").sortedWith(fileNameOrder)
        )
    }

    @Test
    fun `knows videos by their extension`() {
        assertEquals(Kind.Video, kindOf("Movie.MKV", false))
        assertEquals(Kind.Video, kindOf("Clip.m2ts", false))
        assertEquals(Kind.File, kindOf("Movie.srt", false))
        assertEquals(Kind.File, kindOf("Movie.nfo", false))
        assertEquals(Kind.Folder, kindOf("Season 1.mkv", true))
    }

    @Test
    fun `lists folders first, then every file in natural order, without hidden files`() = runTest {
        folder.newFolder("Extras")
        listOf("Movie 10.mkv", "Movie 2.mkv", "Movie 2.el.srt", "Movie 2.nfo", ".hidden").forEach(folder::newFile)

        val entries = library.list(Uri.fromFile(folder.root))

        assertEquals(listOf("Extras", "Movie 2.el.srt", "Movie 2.mkv", "Movie 2.nfo", "Movie 10.mkv"), entries.map(Entry::name))
        assertEquals(listOf(Kind.Folder, Kind.File, Kind.Video, Kind.File, Kind.Video), entries.map(Entry::kind))
    }

    @Test
    fun `deletes a file from the drive and accepts one that is already gone`() = runTest {
        val video = folder.newFile("Movie.mkv")

        library.delete(Uri.fromFile(video))
        library.delete(Uri.fromFile(video))

        assertFalse(video.exists())
    }

    @Test
    fun `deletes a folder with everything in it`() = runTest {
        val season = folder.newFolder("Season 1")
        File(season, "S01E01.mkv").createNewFile()
        File(season, "S01E01.el.srt").createNewFile()
        File(File(season, "Extras").apply { mkdir() }, "Making of.mkv").createNewFile()

        library.delete(Uri.fromFile(season))

        assertFalse(season.exists())
    }

    @Test
    fun `fails when the file is still there after the delete`() {
        assertThrows(IOException::class.java) {
            runBlocking { library.delete(Uri.fromFile(File("/proc/self/status"))) }
        }
    }

    @Test
    fun `finds the folder and the name of a file on a USB drive`() {
        val uri = Uri.fromFile(File("/storage/1234-5678/Σειρά/S01E01.mkv"))

        assertEquals(Uri.fromFile(File("/storage/1234-5678/Σειρά")), uri.parent)
        assertEquals("S01E01.mkv", uri.fileName)
    }
}
