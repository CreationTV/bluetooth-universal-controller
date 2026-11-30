package com.buc.app

import android.app.Application
import com.buc.app.di.AppContainer

/**
 * Process-wide composition root. The container is created lazily by UI code that
 * needs it, so the Application object stays cheap and testable.
 */
class BucApplication : Application() {

    val container: AppContainer by lazy { AppContainer(this) }
}
