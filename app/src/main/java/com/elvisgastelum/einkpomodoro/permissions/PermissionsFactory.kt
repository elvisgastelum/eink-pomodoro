package com.elvisgastelum.einkpomodoro.permissions

import com.elvisgastelum.einkpomodoro.di.AppContainer

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

/** Permission status wired to the real system services. */
fun permissionStatus(container: AppContainer): PermissionStatus =
    SystemPermissionStatus(container.applicationContext)
