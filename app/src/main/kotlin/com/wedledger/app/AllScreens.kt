package com.wedledger.app

import com.wedledger.core.ui.Screens
import com.wedledger.feature.events.events
import com.wedledger.feature.home.home
import com.wedledger.feature.start.start

fun allScreens() = Screens().apply { start(); home(); events() }
