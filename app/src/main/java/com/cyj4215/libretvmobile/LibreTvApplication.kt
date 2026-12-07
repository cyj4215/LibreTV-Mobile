package com.cyj4215.libretvmobile

import android.app.Application
import com.cyj4215.libretvmobile.di.AppContainer

class LibreTvApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
