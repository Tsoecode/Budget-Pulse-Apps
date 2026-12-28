package com.budgetpulse.app.ui.tips

import com.budgetpulse.app.R
import androidx.annotation.DrawableRes


/** The embedded guide: the Bank Jago article behind https://share.google/lwk0l2CEf1GJzNcyI */
const val EMBEDDED_TIPS_URL = "https://www.jago.com/en/blog/saving-tips-for-beginners"
const val TIPS_SHARE_LINK = "https://share.google/lwk0l2CEf1GJzNcyI"

data class Tip(val title: String, val body: String, @DrawableRes val icon: Int)

/** Original wording written for this app (the linked article is shown unchanged in the embedded view). */
val SAVINGS_TIPS = listOf(
    Tip("Set savings aside first", "Choose an amount to save when you get paid. Set up an automatic transfer if your bank supports it.", R.drawable.ic_savings),
    Tip("Try a 50 / 30 / 20 budget", "You could start with about 50% of your income for needs, 30% for wants, and 20% for savings or debt. Adjust the amounts to fit your situation.", R.drawable.ic_pie_chart),
    Tip("Start an emergency fund", "Set aside what you can for unexpected costs. A smaller first target can make it easier to begin.", R.drawable.ic_shield),
    Tip("Track your spending", "Record your purchases, then check the Statistics tab to see where your money went.", R.drawable.ic_edit),
    Tip("Pause before a non-essential purchase", "Wait a day before buying something you do not need. You may decide to keep the money for another goal.", R.drawable.ic_timer),
    Tip("Review recurring payments", "Check subscriptions and other regular charges. Cancel the ones you no longer use.", R.drawable.ic_cancel),
    Tip("Set category limits", "Choose a monthly amount for categories such as food or shopping. Budgets shows how much of each limit you have used.", R.drawable.ic_flag),
    Tip("Give each savings goal a name", "A goal such as a laptop or an emergency fund gives your savings a clear purpose.", R.drawable.ic_emoji_events),
    Tip("Check the exchange rate before paying abroad", "Compare the offered rate with the reference rate in the Market tab. The rate you receive may differ.", R.drawable.ic_currency_exchange)
)
