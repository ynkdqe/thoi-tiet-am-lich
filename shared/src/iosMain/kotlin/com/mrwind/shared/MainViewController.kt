package com.mrwind.shared

import androidx.compose.ui.window.ComposeUIViewController
import com.mrwind.shared.ui.Home
import com.mrwind.shared.ui.HomeHost
import platform.UIKit.UIViewController

interface IosHost : HomeHost

fun mainViewController(host: IosHost): UIViewController =
    ComposeUIViewController { Home(host) }
