package com.wedledger.app.cloud

import android.app.Application
import androidx.compose.runtime.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.*
import kotlinx.coroutines.CoroutineScope

/** This edition never goes online: no account, no syncing, and no permission to use the internet. */
const val HAS_CLOUD = false

fun startEdition(app: Application, db: WedLedgerDatabase, scope: CoroutineScope) = Unit

fun Screens.cloud() = Unit

@Composable fun standing(wedding: String?): Standing = Standing.LOCAL

@Composable
fun AccountEntry(location: AccountLocation) {
    if (location != AccountLocation.SETTINGS) return
    var open by remember { mutableStateOf(false) }
    Rows({ Line(t(R.string.name_on_this_phone), icon = Sym.Badge, arrow = true, onClick = { open = true }) })
    if (open) Sheet(t(R.string.name_on_this_phone), { open = false }) { ProfilePanel() }
}
