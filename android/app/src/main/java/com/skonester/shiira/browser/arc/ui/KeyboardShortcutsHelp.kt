package com.skonester.shiira.browser.arc.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import com.skonester.shiira.browser.R

private const val CTRL = KeyEvent.META_CTRL_ON
private const val SHIFT = KeyEvent.META_SHIFT_ON
private const val ALT = KeyEvent.META_ALT_ON

/**
 * The shortcuts in BrowserKeyboardShortcuts.kt, for the list Android shows with Meta + /.
 * Keep the two in step.
 */
internal fun keyboardShortcutGroups(context: Context): List<KeyboardShortcutGroup> {
    fun key(label: Int, code: Int, modifiers: Int = CTRL) = KeyboardShortcutInfo(context.getString(label), code, modifiers)
    fun group(label: Int, vararg items: KeyboardShortcutInfo) = KeyboardShortcutGroup(context.getString(label), items.toList())
    return listOf(
        group(
            R.string.arc_keys_tabs,
            key(R.string.new_tab, KeyEvent.KEYCODE_T),
            key(R.string.new_incognito_tab, KeyEvent.KEYCODE_N, CTRL or SHIFT),
            key(R.string.close_tab, KeyEvent.KEYCODE_W),
            key(R.string.arc_cmd_reopen, KeyEvent.KEYCODE_T, CTRL or SHIFT),
            key(R.string.arc_keys_next_tab, KeyEvent.KEYCODE_TAB),
            key(R.string.arc_keys_previous_tab, KeyEvent.KEYCODE_TAB, CTRL or SHIFT),
            key(R.string.arc_keys_pin, KeyEvent.KEYCODE_D, CTRL or SHIFT),
            key(R.string.arc_split, KeyEvent.KEYCODE_BACKSLASH, CTRL or SHIFT)
        ),
        group(
            R.string.arc_settings_spaces,
            key(R.string.arc_sidebar, KeyEvent.KEYCODE_S, CTRL or SHIFT),
            key(R.string.arc_keys_first_space, KeyEvent.KEYCODE_1, ALT),
            key(R.string.arc_keys_next_space, KeyEvent.KEYCODE_DPAD_RIGHT, CTRL or ALT),
            key(R.string.arc_keys_previous_space, KeyEvent.KEYCODE_DPAD_LEFT, CTRL or ALT),
            key(R.string.arc_cmd_archived, KeyEvent.KEYCODE_A, CTRL or SHIFT)
        ),
        group(
            R.string.arc_keys_page,
            key(R.string.arc_keys_address, KeyEvent.KEYCODE_L),
            key(R.string.arc_keys_back, KeyEvent.KEYCODE_DPAD_LEFT, ALT),
            key(R.string.arc_keys_forward, KeyEvent.KEYCODE_DPAD_RIGHT, ALT),
            key(R.string.arc_keys_reload, KeyEvent.KEYCODE_R),
            key(R.string.find_in_page, KeyEvent.KEYCODE_F),
            key(R.string.copy_link, KeyEvent.KEYCODE_C, CTRL or SHIFT),
            key(R.string.arc_copy_markdown, KeyEvent.KEYCODE_C, CTRL or ALT or SHIFT),
            key(R.string.arc_capture_page, KeyEvent.KEYCODE_2, CTRL or SHIFT),
            key(R.string.bookmark_add_title, KeyEvent.KEYCODE_D),
            key(R.string.arc_cmd_save_page, KeyEvent.KEYCODE_S),
            key(R.string.menu_print, KeyEvent.KEYCODE_P),
            key(R.string.arc_keys_zoom_in, KeyEvent.KEYCODE_EQUALS),
            key(R.string.arc_keys_zoom_out, KeyEvent.KEYCODE_MINUS),
            key(R.string.arc_keys_zoom_reset, KeyEvent.KEYCODE_0)
        ),
        group(
            R.string.arc_keys_shiira,
            key(R.string.arc_little, KeyEvent.KEYCODE_N, CTRL or ALT),
            key(R.string.arc_keys_keep_little, KeyEvent.KEYCODE_O),
            key(R.string.bookmarks, KeyEvent.KEYCODE_B),
            key(R.string.history, KeyEvent.KEYCODE_H),
            key(R.string.downloads, KeyEvent.KEYCODE_J),
            key(R.string.delete_browsing_data, KeyEvent.KEYCODE_DEL, CTRL or SHIFT),
            key(R.string.settings, KeyEvent.KEYCODE_COMMA)
        )
    )
}

internal fun hasHardwareKeyboard(context: Context): Boolean =
    context.resources.configuration.keyboard == Configuration.KEYBOARD_QWERTY

internal fun showKeyboardShortcuts(context: Context) {
    var current: Context? = context
    while (current is ContextWrapper && current !is Activity) current = current.baseContext
    (current as? Activity)?.requestShowKeyboardShortcuts()
}
