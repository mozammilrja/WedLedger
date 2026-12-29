package com.wedledger.app.cloud

import android.app.Application
import androidx.compose.runtime.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.*
import kotlinx.coroutines.CoroutineScope

/** This edition has pages for an account, for syncing and for the family. */
const val HAS_CLOUD = true

fun startEdition(app: Application, db: WedLedgerDatabase, scope: CoroutineScope) {
    startFirebase(app)
    Sync.start(app, db, scope)
}

/** How the wedding that is open stands towards the cloud, for the small line under the app's name. */
@Composable
fun standing(wedding: String?): Standing {
    if (client == null || wedding == null) return Standing.LOCAL
    val uid = accountState.now()?.uid
    val turn = Sync.updates.now()
    val l by
        produceState<Link?>(null, uid, wedding, turn) {
            value = uid?.let { Sync.journal.links(it).find { l -> l.wedding == wedding } }
        }
    return l?.standing() ?: Standing.LOCAL
}

@Composable
fun AccountEntry(location: AccountLocation) {
    val go = LocalGo.current
    if (location == AccountLocation.BACKUP)
        Rows({
            Line(
                t(R.string.google_drive_backup_title),
                icon = Sym.AddToDrive,
                arrow = true,
                onClick = { go(Scr.SY03) },
            )
        })
    else {
        val user = desk().state.now().user
        Rows(
            {
                Line(
                    t(if (user == null) R.string.sign_in_or_create_account else R.string.account_and_security),
                    user?.email ?: t(R.string.optional_everything_works_without),
                    plainSub = true,
                    icon = Sym.AccountCircle,
                    arrow = true,
                    onClick = { go(if (user == null) Scr.A01 else Scr.A04) },
                )
            },
            if (location == AccountLocation.SETTINGS)
                ({
                    Line(t(R.string.family_cloud_sync), icon = Sym.CloudSync, arrow = true, onClick = { go(Scr.SY01) })
                })
            else null,
        )
    }
}
