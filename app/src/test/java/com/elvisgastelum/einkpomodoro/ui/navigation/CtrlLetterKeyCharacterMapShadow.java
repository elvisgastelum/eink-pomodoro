package com.elvisgastelum.einkpomodoro.ui.navigation;

import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowKeyCharacterMap;

/**
 * On a device a letter pressed with Ctrl produces no character: a key character map behavior must
 * match Ctrl exactly, and the stock maps have none for letters, so a text field types nothing for
 * Ctrl+G and passes it on. Robolectric 4.18.1's {@link ShadowKeyCharacterMap} looks only at Shift
 * and turns Ctrl+G into "g"; this shadow restores the device rule. It is Java because Kotlin can't
 * hide the parent's static method.
 */
@Implements(KeyCharacterMap.class)
public class CtrlLetterKeyCharacterMapShadow extends ShadowKeyCharacterMap {

    @Implementation
    protected static char nativeGetCharacter(long ptr, int keyCode, int metaState) {
        if ((metaState & KeyEvent.META_CTRL_ON) != 0) return 0;
        return ShadowKeyCharacterMap.nativeGetCharacter(ptr, keyCode, metaState);
    }
}
