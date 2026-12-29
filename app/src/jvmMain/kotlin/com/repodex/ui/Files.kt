package com.repodex.ui

import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.FilenameFilter
import javax.swing.JFileChooser
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter

// The file windows of the computer, and the clipboard.
object Files {
    private const val MAC_FOLDERS = "apple.awt.fileDialogForDirectories"
    private val windows = System.getProperty("os.name").startsWith("Windows")

    // Java can not open the folder window of Windows, nor any of a Linux desktop. Those get its own, in the look of the system.
    private val ownFiles = Keys.mac || windows

    fun pickFolder(title: String): File? {
        if (!Keys.mac) return drawn(title, JFileChooser.DIRECTORIES_ONLY)
        System.setProperty(MAC_FOLDERS, "true")
        return try {
            native(title, FileDialog.LOAD)
        } finally {
            System.clearProperty(MAC_FOLDERS)
        }
    }

    // A null extension shows every file, for programs on Mac and Linux, which have none.
    fun pickFile(title: String, extension: String?): File? {
        if (!ownFiles) return drawn(title, JFileChooser.FILES_ONLY, extension?.let { FileNameExtensionFilter(it, it) })
        return native(title, FileDialog.LOAD, extension?.let { "*.$it" }.takeIf { windows }) {
            if (extension != null) filenameFilter = FilenameFilter { _, name -> name.endsWith(".$extension", ignoreCase = true) }
        }
    }

    fun pickSourceFile(): File? = pickFile("Open a source file", "js")

    fun saveAs(title: String, name: String): File? {
        if (ownFiles) return native(title, FileDialog.SAVE, name)
        val c = chooser(title).apply { selectedFile = File(name) }
        return if (c.showSaveDialog(front()) == JFileChooser.APPROVE_OPTION) c.selectedFile else null
    }

    fun copy(text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }

    private fun native(title: String, mode: Int, name: String? = null, more: FileDialog.() -> Unit = {}): File? {
        val dialog = FileDialog(front(), title, mode).apply { file = name; more() }
        try {
            dialog.isVisible = true
            return dialog.files.firstOrNull()
        } finally {
            dialog.dispose()
        }
    }

    private fun drawn(title: String, mode: Int, filter: FileNameExtensionFilter? = null): File? {
        val c = chooser(title).apply {
            fileSelectionMode = mode
            if (filter != null) fileFilter = filter
        }
        return if (c.showOpenDialog(front()) == JFileChooser.APPROVE_OPTION) c.selectedFile else null
    }

    private fun chooser(title: String): JFileChooser {
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
        return JFileChooser(File(System.getProperty("user.home"))).apply { dialogTitle = title }
    }

    // The window the person is in, so the file window opens over it.
    private fun front(): Frame? = Frame.getFrames().let { all -> all.firstOrNull { it.isActive } ?: all.firstOrNull { it.isShowing } }
}
