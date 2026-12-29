package com.wedledger.core.data

import com.wedledger.core.database.RecordsDao
import com.wedledger.core.finance.MoneyRecords
import com.wedledger.core.inventory.KitchenRecords
import com.wedledger.core.model.Wedding

/** All money records of a wedding. Call it inside a transaction, so the tables belong to the same moment. */
suspend fun RecordsDao.money(w: Wedding): MoneyRecords =
    w.id.let { id ->
        MoneyRecords(
            w,
            listCategory(id),
            listCeremony(id),
            listMember(id),
            listAccount(id),
            listVendor(id),
            listQuote(id),
            listQuoteLine(id),
            listContract(id),
            listMilestone(id),
            listExpense(id),
            listExpenseSplit(id),
            listCredit(id),
            listPayment(id),
            listAllocation(id),
            listRefund(id),
            listDeposit(id),
            listDepositClose(id),
            listTransfer(id),
            listLoan(id),
            listLoanRepayment(id),
            listReimbursement(id),
            listContribution(id),
            listContributionReceipt(id),
            listGift(id),
            listBudgetChange(id),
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

suspend fun RecordsDao.kitchen(id: String): KitchenRecords =
    KitchenRecords(
        listGroceryItem(id),
        listGroceryGroup(id),
        listPackSize(id),
        listStore(id),
        listNeed(id),
        listPurchase(id),
        listPurchaseLine(id),
        listStockMove(id),
        listReservation(id),
        listSupplierRate(id),
        listWorker(id),
        listAttendance(id),
        listWageBill(id),
        listRental(id),
        listDish(id),
        listRecipeLine(id),
        listContract(id),
    )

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
