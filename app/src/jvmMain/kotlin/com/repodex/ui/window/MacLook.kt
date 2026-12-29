package com.repodex.ui.window

import com.repodex.ui.Keys
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer

// Tells a Mac which look the app has, so the window buttons, menus and file dialogs match its theme.
internal object MacLook {
    private val runtime by lazy { NativeLibrary.getInstance("objc") }

    // Null follows the computer.
    fun set(dark: Boolean?) {
        if (!Keys.mac) return
        runCatching {
            val app = send(type("NSApplication"), "sharedApplication") ?: return
            val look = dark?.let {
                val name = send(type("NSString"), "stringWithUTF8String:", if (it) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua")
                send(type("NSAppearance"), "appearanceNamed:", name)
            }
            // Windows may only be changed on the main thread of the app.
            send(app, "performSelectorOnMainThread:withObject:waitUntilDone:", selector("setAppearance:"), look, 0)
        }
    }

    private fun call(name: String): Function = runtime.getFunction(name)

    private fun type(name: String): Pointer? = call("objc_getClass").invokePointer(arrayOf(name))

    private fun selector(name: String): Pointer? = call("sel_registerName").invokePointer(arrayOf(name))

    private fun send(target: Pointer?, message: String, vararg values: Any?): Pointer? =
        call("objc_msgSend").invokePointer(arrayOf(target, selector(message), *values))
}
