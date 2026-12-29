package com.wedledger.core.data

import com.wedledger.core.database.RecordsDao
import com.wedledger.core.finance.MoneyRecords
import com.wedledger.core.inventory.KitchenRecords
import com.wedledger.core.model.Wedding

/**
 * All money records of a wedding. Call it inside a transaction, so the tables belong to the same moment. With [before],
 * read in this same transaction, only the tables in [written] are read again.
 */
suspend fun RecordsDao.money(
    w: Wedding,
    before: MoneyRecords? = null,
    written: Set<String> = emptySet(),
): MoneyRecords {
    suspend fun <T> of(table: String, old: List<T>?, read: suspend (String) -> List<T>) =
        if (old == null || table in written) read(w.id) else old
    return MoneyRecords(
        w,
        of("categories", before?.categories) { listCategory(it) },
        of("ceremonies", before?.ceremonies) { listCeremony(it) },
        of("members", before?.members) { listMember(it) },
        of("accounts", before?.accounts) { listAccount(it) },
        of("vendors", before?.vendors) { listVendor(it) },
        of("quotes", before?.quotes) { listQuote(it) },
        of("quote_lines", before?.quoteLines) { listQuoteLine(it) },
        of("contracts", before?.contracts) { listContract(it) },
        of("milestones", before?.milestones) { listMilestone(it) },
        of("expenses", before?.expenses) { listExpense(it) },
        of("expense_splits", before?.splits) { listExpenseSplit(it) },
        of("credits", before?.credits) { listCredit(it) },
        of("payments", before?.payments) { listPayment(it) },
        of("allocations", before?.allocations) { listAllocation(it) },
        of("refunds", before?.refunds) { listRefund(it) },
        of("deposits", before?.deposits) { listDeposit(it) },
        of("deposit_ends", before?.depositCloses) { listDepositClose(it) },
        of("transfers", before?.transfers) { listTransfer(it) },
        of("loans", before?.loans) { listLoan(it) },
        of("loan_repayments", before?.repayments) { listLoanRepayment(it) },
        of("reimbursements", before?.reimbursements) { listReimbursement(it) },
        of("contributions", before?.contributions) { listContribution(it) },
        of("contribution_receipts", before?.receipts) { listContributionReceipt(it) },
        of("gifts", before?.gifts) { listGift(it) },
        of("budget_changes", before?.budgetChanges) { listBudgetChange(it) },
    )
}

internal val MONEY_TABLES =
    arrayOf(
        "weddings",
        "categories",
        "ceremonies",
        "members",
        "accounts",
        "vendors",
        "quotes",
        "quote_lines",
        "contracts",
        "milestones",
        "expenses",
        "expense_splits",
        "credits",
        "payments",
        "allocations",
        "refunds",
        "deposits",
        "deposit_ends",
        "transfers",
        "loans",
        "loan_repayments",
        "reimbursements",
        "contributions",
        "contribution_receipts",
        "gifts",
        "budget_changes",
    )

/** The same for everything in the kitchen and the stores. */
suspend fun RecordsDao.kitchen(
    id: String,
    before: KitchenRecords? = null,
    written: Set<String> = emptySet(),
): KitchenRecords {
    suspend fun <T> of(table: String, old: List<T>?, read: suspend (String) -> List<T>) =
        if (old == null || table in written) read(id) else old
    return KitchenRecords(
        of("grocery_items", before?.items) { listGroceryItem(it) },
        of("grocery_groups", before?.groups) { listGroceryGroup(it) },
        of("pack_sizes", before?.packs) { listPackSize(it) },
        of("stores", before?.stores) { listStore(it) },
        of("needs", before?.needs) { listNeed(it) },
        of("purchases", before?.purchases) { listPurchase(it) },
        of("purchase_lines", before?.lines) { listPurchaseLine(it) },
        of("stock_moves", before?.moves) { listStockMove(it) },
        of("reservations", before?.reservations) { listReservation(it) },
        of("supplier_rates", before?.rates) { listSupplierRate(it) },
        of("workers", before?.workers) { listWorker(it) },
        of("attendance", before?.attendance) { listAttendance(it) },
        of("wage_bills", before?.wageBills) { listWageBill(it) },
        of("rentals", before?.rentals) { listRental(it) },
        of("dishes", before?.dishes) { listDish(it) },
        of("recipe_lines", before?.recipes) { listRecipeLine(it) },
        of("contracts", before?.contracts) { listContract(it) },
    )
}

internal val KITCHEN_TABLES =
    arrayOf(
        "weddings",
        "grocery_items",
        "grocery_groups",
        "pack_sizes",
        "stores",
        "needs",
        "purchases",
        "purchase_lines",
        "stock_moves",
        "reservations",
        "supplier_rates",
        "workers",
        "attendance",
        "wage_bills",
        "rentals",
        "dishes",
        "recipe_lines",
        "contracts",
    )
