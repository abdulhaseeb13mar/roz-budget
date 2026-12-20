# Roz Budget user guide

Roz Budget records what you spend and shows where the money goes. Everything is kept on your phone. If you
turn on Google Drive backups, a copy also goes to a folder in your own Drive.

## Adding an expense

- Tap **+** at the bottom right of Home, Explore or Insights.
- Without opening the app, you can also:
  - long-press Roz Budget's icon and choose **Add expense**;
  - use the **Add expense** widget;
  - tap **+** on the **This month** widget.
- Type the amount on the keypad. To add several amounts together, use **+** on the keypad: `450 + 120`
  saves 570.
- Pick a category. The most likely ones for this time of day come first; search to find any other.
- Add a note, or change the date and time, if you like. Then save.
- Tick **Keep adding** to enter several expenses in a row.
- To change an expense, tap it. To delete one, swipe it away; **Undo** brings it back.
- Deleted expenses also stay in **Settings › Recently deleted**, where you can restore them one by one or
  all at once.

## Home

- Home shows the current month: the total, how it compares with the same days last month, a bar of your
  top categories, and the expenses day by day.
- Use ◀ ▶ to move between months.

## Explore

Explore answers "how much did I spend on…" for any dates and categories.

- **Periods.** Choose a preset (this week, this month, this year…) or any dates. ◀ ▶ step through
  periods.
- **Totals.** Bars show the total per day, week, weekend, month, quarter or year, with the average, the
  highest and the lowest. Tap a bar to list its expenses.
- **Filters** narrow the list by category, amount, days of the week, note or how the expense was added.
- **Search** finds text in notes, categories or amounts.
- **Save this view** keeps the current period and filters under a name, in **Saved views**. A view saved
  as "this month" always shows the current month.
- **Change many at once.** Long-press an expense to start selecting. You can then move the selected
  expenses to another category or delete them.
- **Export as CSV** shares the filtered list as a spreadsheet file.

## Insights

- Insights summarises a period: the total and its trend, the biggest categories, and changes worth
  noticing (categories rising or falling, unusual expenses, regular monthly payments).
- Tap a category for its own page: total, share, how often, average expense and recent history.
- **Compare two periods** sets two periods side by side: the previous period, a year earlier, or any
  dates. While a period is still running, it is compared with the same number of days.
- **Months by year** is a table of every month of every year, shaded from your lowest month to your
  highest.

## Categories

**Settings › Categories** lets you:

- rename and reorder categories;
- change their icons and colours;
- group categories under a parent, at most two levels deep;
- archive categories you no longer use;
- merge two categories into one.

## Widgets

Long-press your home screen, choose **Widgets**, then **Roz Budget**:

- **This month** shows this month's spending by category, with a **+** button. Make it wider to see a
  legend.
- **Add expense** is a single button.

## Backups

Roz Budget has three kinds of backup. Use Google Drive for automatic backups; the other two are extra safety.

### Google Drive (automatic)

1. Open **Settings › Backup & restore** and tap **Connect Google Drive**.
2. Approve access in Google's window. Roz Budget can see only the files it creates, in a folder called
   **Roz Budget Backups** in your Drive.
3. Allow notifications when asked, so Roz Budget can tell you if backups stop working.

Backups then run by themselves: twice a day by default. You can change this under **Automatic backups**,
from 3 times a day down to once a year.

- A backup runs only when there is something new and the phone is online with enough battery. If the
  phone missed a backup, it runs soon after you next open Roz Budget.
- **Back up now** makes one straight away.
- The screen shows the last backup, the next one, and recent attempts. If backups fail for twice the
  chosen interval, you get a notification. If Google asks you to approve access again, you also get a
  notification; tap **Reconnect**.
- Old backups thin out automatically. Drive keeps:
  - every backup from the last week;
  - then one a week for 3 months;
  - then one a month for 2 years;
  - then one a year.
- **Disconnect** stops backups on this phone. Your backups stay in Drive. To remove Roz Budget's access to
  your Google account completely, use the **Open Google Account** link in the same dialog.

### Android's backup (automatic, safety net)

Android also keeps a copy of your Roz Budget data with your Google account. When you install Roz Budget on a
new phone signed in to the same account, the Welcome screen offers **Restore my data**.

### Backup files (by hand)

**Export backup file** creates a `.rozbudget` file. Save it anywhere through the share sheet: email,
Drive, a messaging app, or the phone's storage.

## Restoring and importing

Choose one of these:

- **Restore from Google Drive** (in Backup & restore, or on the Welcome screen of a new phone) lists your
  Drive backups, newest first.
- **Import a backup file** opens a `.rozbudget` file.

Before anything changes, you see what the backup holds. Then:

- **Into an empty Roz Budget**, the backup is restored as it is.
- **Into a Roz Budget that already has data**, choose one:
  - **Merge (recommended)** adds what is new. When a record differs, the newer edit wins. Importing the
    same file twice changes nothing.
  - **Replace** puts the backup in place of your data. Roz Budget keeps a copy of your data first. **Undo**
    on the result screen puts it back. So does **Put back your data from before the last Replace** in
    Backup & restore, until the next Replace.

Every import checks each record afterwards and tells you if anything didn't match.

## Moving to a new phone

1. On the old phone, open Backup & restore and tap **Back up now**. If Drive isn't connected, use
   **Export backup file** instead.
2. On the new phone, install Roz Budget. The Welcome screen offers:
   - **Restore my data** (from Android's backup), if it found one;
   - **Restore from Google Drive**: connect, then pick the newest backup;
   - **Import existing Roz Budget data**: open the file you exported.

## Settings

| Setting | What it does |
|---|---|
| Theme | System default, light or dark |
| Open the app on | Home, or straight into Add expense |
| Keypad layout | 1 2 3 on top (phone) or 7 8 9 on top (calculator) |
| Currency, symbol, digit grouping, decimals | Your currency starts as your phone's country's; pick another from the list (it relabels amounts, it doesn't convert them). How amounts look: `Rs 1,250,000` or `Rs 12,50,000`, with or without decimals. Amounts keep two decimal places, so three-decimal currencies (KWD, BHD, OMR) show two |
| Week starts on, weekend days | Used by weekly totals and the weekend filter |
| Month starts on day | For a monthly cycle that follows payday instead of the calendar |
| Year starts in | For a financial year instead of January–December |
| Data health check | Checks that every total matches your records, and rebuilds them if not |
| Delete all data | Removes everything from this phone after you keep a backup; Roz Budget then opens as if just installed |
| Send feedback | Opens an email to hello@rozbudget.download with the app's and Android's versions filled in, and nothing else |
| Open-source licences | The libraries Roz Budget is built with |
| Crash log | If Roz Budget ever crashes, the details stay on this phone. Share them only if you want to report a problem. |

## Privacy

- Roz Budget has no ads, no analytics and no account of its own.
- It connects to the internet only for Google Drive backups, and only after you connect Drive.
- Your data leaves the phone only:
  - to your own Google Drive;
  - to Android's backup in your Google account;
  - in files you share yourself.
