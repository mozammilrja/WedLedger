package com.wedledger.app.cloud

import android.app.Application
import androidx.compose.runtime.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.designsystem.*
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*
import kotlinx.coroutines.CoroutineScope

fun startEdition(app: Application, db: WedLedgerDatabase, scope: CoroutineScope) {
    startFirebase(app)
    Sync.start(app, db, scope)
}

@Composable
fun AccountEntry(location: AccountLocation) {
    val hindi = LocalLang.current == Lang.HI
    var page by remember { mutableStateOf("") }
    val account = if (hindi) "खाता और सिंक" else "Account and sync"
    val drive = if (hindi) "Google Drive बैकअप" else "Google Drive backup"
    Panel {
        if (location == AccountLocation.BACKUP)
            Line(drive, icon = Sym.EnhancedEncryption, arrow = true, onClick = { page = "drive" })
        else Line(account, icon = Sym.Person, arrow = true, onClick = { page = "account" })
    }
    if (page.isNotEmpty())
        Sheet(if (page == "drive") drive else account, { page = "" }) {
            when (page) {
                "drive" -> DrivePanel()
                "account" -> AccountPanel { page = "sync" }
            }
        }
}
