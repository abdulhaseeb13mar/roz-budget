package app.rozbudget.di

import android.content.Context
import android.content.Intent
import app.rozbudget.MainActivity
import app.rozbudget.QuickAddActivity
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.widget.WidgetLaunches
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object WidgetLaunchesModule {
    @Provides
    fun widgetLaunches(): WidgetLaunches = object : WidgetLaunches {
        override fun home(context: Context) = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SHOW_HOME, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        override fun addExpense(context: Context) = Intent(context, QuickAddActivity::class.java)
            .putExtra(QuickAddActivity.EXTRA_SOURCE, TransactionSource.WIDGET.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
