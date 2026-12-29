package com.wedledger.app

import com.wedledger.app.cloud.cloud
import com.wedledger.core.ui.Screens
import com.wedledger.feature.calculators.calculators
import com.wedledger.feature.checks.checks
import com.wedledger.feature.documents.documents
import com.wedledger.feature.events.events
import com.wedledger.feature.gifts.gifts
import com.wedledger.feature.guests.guests
import com.wedledger.feature.home.home
import com.wedledger.feature.kitchen.kitchen
import com.wedledger.feature.money.money
import com.wedledger.feature.planning.planning
import com.wedledger.feature.scan.scan
import com.wedledger.feature.settings.settings
import com.wedledger.feature.shopping.shopping
import com.wedledger.feature.start.start
import com.wedledger.feature.stay.stay
import com.wedledger.feature.traditions.traditions
import com.wedledger.feature.vendors.vendors

fun allScreens() =
    Screens().apply {
        start()
        home()
        events()
        money()
        vendors()
        guests()
        kitchen()
        shopping()
        stay()
        gifts()
        calculators()
        planning()
        documents()
        settings()
        scan()
        traditions()
        checks()
        cloud()
    }
