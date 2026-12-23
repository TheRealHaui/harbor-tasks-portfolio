# User guide

This guide is for everyone who records working time. Admins and exporters do the same things for their own time.
Their extra functions are described in the [admin guide](admin-guide.md) and the [analysis guide](analysis-guide.md).

## Logging in

Open the address your administrator gave you, for example `http://timetracker.example.com`. Log in with your
username and password.

**First login / password reset:** your administrator gives you a temporary password. Right after logging in you
are asked to choose your own password (at least 10 characters). You cannot use the application until you have
done that.

To change your password later, click **password** at the top right. To log out, click **log out**. Sessions end
automatically after 8 hours without activity.

## The "My time" page

The page has three parts:

1. **Timer**: start and stop a running clock.
2. **Add entry**: record time afterwards.
3. **Week overview**: all your entries for one week, with daily and weekly totals.

![My time page](images/time-week.png)

Time is always booked on a **project**, which belongs to a client. Choosing a **task** is optional. Only the
tasks of the selected project are offered. The project list contains only active projects; ask an admin if a
project is missing.

### Using the timer

1. Choose a project (and optionally a task), and optionally type a description.
2. Click **Start**.

While the timer runs, the page shows a red dot, the elapsed time, and the project. You can close the browser:
the timer keeps running on the server.

* **Stop** ends the timer and creates the entry with the exact start and end time.
* Starting another timer (the button then says **Switch**) stops the running one first. This lets you jump
  between projects without gaps.
* A timer that ran **less than one minute** is discarded when stopped, because it was most likely started by
  mistake.
* To change the project or description of a running timer, click **edit** next to it.
* A timer that runs past midnight is booked on the day it was started. If you forgot to stop it, edit the times
  afterwards.

### Adding an entry manually

Fill in the date and project, then **either**

* **From** and **To** (for example 09:00 to 12:30), **or**
* a **duration**. Accepted formats: `1:30`, `1.5`, `1,5`, `1h30m`, `90m`, `45min`.

**Billable** is taken from the project by default. Choose "yes" or "no" to override it for this entry.

Rules the application checks:

* The end time must be after the start time. An entry cannot span midnight; split it into two entries instead.
* An entry can be at most 24 hours long.
* Entries with times must not overlap your other entries with times. Entries with only a duration are not
  checked for overlap.
* The date can be at most one month in the future.
* The description can have at most 1000 characters.

If something is wrong, the form keeps your input and shows what to fix.

### Week overview, editing and deleting

* Use **« previous** / **next »** to move between weeks. **this week** jumps back. Today is highlighted.
* Every entry shows its time range (if it has one), project, description, a *non-billable* tag where it
  applies, the source (*timer*, *manual*, *import*) and the duration.
* **edit** opens the entry. You can change everything. To switch from times to a duration, clear From/To and fill
  in the duration.
* **delete** removes the entry after a confirmation. This cannot be undone.

You only see your own entries. Nobody else can edit them, not even admins. Admins and exporters can see them in
reports.

## Importing entries from JSON

Use this to bring in time recorded elsewhere, for example in another tool or a spreadsheet you converted.

1. Go to **Import**.
2. Choose a `.json` file, or paste the JSON into the text box.
3. Tick **Only check, don't save** to test the file first (recommended).
4. Click **Import**.

How it works:

* **All or nothing:** if even one entry has a problem, nothing is imported. You get a list of all problems with
  the entry numbers (`Entry #3: Unknown project 'Webiste' for client 'ACME Corp'`).
* Clients, projects and tasks are matched **by name**, case-insensitive. They must already exist. Ask an admin to
  create missing ones.
* The same rules as for manual entries apply, including the overlap check. The overlap check also compares the
  entries within the file.
* Imported entries are added to **your** time sheet and marked with source *import*.
* **Undo:** the "Previous imports" list on the same page shows your last 50 imports. **undo** removes all
  entries of that import in one step. It does not touch entries you created manually.

Minimal example:

```json
{
  "entries": [
    { "date": "2026-12-01", "start": "09:00", "end": "12:30",
      "client": "ACME Corp", "project": "Website Relaunch", "task": "Backend",
      "description": "API for product search" },
    { "date": "2026-12-01", "duration": "1:15",
      "client": "ACME Corp", "project": "Website Relaunch" }
  ]
}
```

The full format with all fields is in [import-format.md](import-format.md). A sample file can be downloaded on the
import page.

## Frequently asked questions

**The timer shows a wrong elapsed time.** The browser shows the elapsed time based on your computer's clock and
time zone. The stored times use the server's time zone (usually Europe/Vienna). If your computer is in another
time zone, the live display is off. The stored entry is correct.

**I can't select a project.** It is inactive or doesn't exist yet. Ask an admin.

**I deleted an entry by mistake.** It cannot be restored from the application. Re-enter it. Admins can restore
from a database backup in serious cases.
