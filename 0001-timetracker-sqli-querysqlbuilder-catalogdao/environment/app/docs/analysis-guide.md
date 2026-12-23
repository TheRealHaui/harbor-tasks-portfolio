# Analysis & export guide

For users with the role **EXPORTER** or **ADMIN**. Open **Analysis & export** in the menu.

The page has a **builder** on the left and a **live preview** on the right. Every change in the builder updates
the preview within a fraction of a second. When the result looks right, export it or save it.

![Analysis view with pivot](images/analysis-pivot.png)

Data basis: all **finished** time entries of **all users**. Running timers are never included.

## 1. Summary or detail list

* **Summary**: rows are groups (for example one row per client and month), columns are numbers (hours,
  entries, ...).
* **Detail list**: one row per time entry, with the columns you choose. Use this for raw data exports, such as
  an attachment to an invoice.

## 2. Summary: group by

Click a **+ chip** to add a grouping field. The order matters: the first field is the outermost grouping and is
also used for sorting. Use ↑ / ↓ to reorder and ✕ to remove.

| Field | Values |
|---|---|
| User | Display name |
| Client | Client name |
| Project | Project name (shown as "Client / Project" if Client is not also grouped) |
| Task | Task name, "(no task)" for entries without one |
| Date | Single day |
| Week (Monday) | Date of the Monday of the week |
| Month | `2026-11` |
| Quarter | `2026-Q4` |
| Year | `2026` |
| Weekday | Mon … Sun (sorted Monday first) |
| Billable | yes / no |
| Source | TIMER / MANUAL / IMPORT |

With no grouping field you get a single row with the overall numbers.

### Pivot

**Pivot (as columns)** turns one of the grouping fields into columns. Example: group by *User* and *Month*,
pivot *Month* → one row per user and one column per month, plus a **Total** column and row.

* A pivot needs exactly **one** measure.
* Totals are only shown for measures that can be added up (hours, entries).
* Column headers cannot be used for sorting while a pivot is active.

## 3. Summary: measures

| Measure | Meaning |
|---|---|
| Hours | Sum of durations, in decimal hours (1.50 = 1 h 30 min) |
| Billable hours / Non-billable hours | Same, split by the billable flag |
| Billable % | Billable hours / all hours × 100 |
| Entries | Number of time entries |
| Avg hours per entry | Average duration |
| Person-days worked | Distinct combinations of user and date |
| Distinct users | Number of different users |
| First date / Last date | Earliest / latest work date in the group |

## 4. Detail list: columns

Entry ID, Date, User, Username, Client, Project, Project code, Task, Start, End, Hours (decimal), Duration
(h:mm), Description, Billable, Source. Add, reorder and remove them like grouping fields. Entries without
start/end (duration only) have empty Start/End.

The detail list is sorted newest first unless you click a column header.

![Detail list](images/analysis-detail.png)

## 5. Period

| Option | Meaning (example for "today = Tue 15.12.2026") |
|---|---|
| All time | No date restriction |
| Today / Yesterday | |
| This week / Last week | Monday–Sunday: 14.–20.12. / 7.–13.12. |
| This month / Last month | 1.–31.12. / 1.–30.11. |
| This quarter / Last quarter | Q4 / Q3 |
| This year / Last year | |
| Last 7 / 30 / 90 days | Including today |
| Last 12 months | 16.12.2025 – 15.12.2026 |
| Custom range | From/To dates; either may be empty (open end) |

Relative periods are **resolved when the query runs**. A saved export with "Last month" always delivers the
previous month. Use this for recurring monthly reports.

## 6. Filters

* **Users, Clients, Projects, Tasks**: open the section, tick entries (the search box narrows long lists).
  Nothing ticked means no restriction. The project list only shows projects of the ticked clients, and the
  task list only tasks of the ticked projects.
* **Billable**: all / only billable / only non-billable.
* **Source**: timer / manual / import. Nothing ticked means all.
* **Description contains**: case-insensitive text search. `%` and `_` are searched literally.
* **Min. hours per group** (summary only): hides groups below the threshold, for example "projects with at
  least 10 hours". No totals row is shown while this filter is active, because it would not match the visible
  rows.

## 7. Sorting and row limit

* Click a column header to sort ascending, again for descending, a third time to reset.
* **Limit** restricts the number of rows (for example a top 10 together with sorting by hours, descending).
* The **preview** shows at most 500 rows (`app.analysis.preview-limit`). If there are more, the info line says
  "preview is cut off". **Exports** contain up to 100,000 rows (`app.analysis.export-limit`). If even that is
  exceeded, the Excel export notes it on the "Query" sheet and the PDF export at the end.
* The **totals row** (bold, at the bottom) is calculated over **all** matching entries, not just the rows shown.

## 8. Exporting

Enter a **title** (used in the file name and inside the file), then click a format:

| Format | Content | Use for |
|---|---|---|
| **Excel** (.xlsx) | Sheet "Data" with real numbers and dates, autofilter, frozen header, totals row; sheet "Query" with title, author, time, and all filter settings | Further calculation, controlling |
| **CSV** | Header + rows + totals, UTF-8 with BOM, comma-separated (admins can switch to `;`) | Import into other systems |
| **JSON** | `meta` (title, author, time, the query definition), `columns`, `rows` as objects, `totals` | Integrations, scripts |
| **PDF** | Printable table with title and filter summary, landscape for wide tables, max. 5000 rows | Sending to customers, archiving |

Number formats: hours are decimal (7.50). Detail lists can also contain the "Duration (h:mm)" column.

The CSV export puts an apostrophe in front of text values that start with `=`, `+`, `-` or `@`, so that Excel
does not execute them as formulas.

## 9. Saved exports

A saved export stores the complete builder state: mode, fields, measures, pivot, period, filters, sort and limit.

* **Save** (first time) / **Save as new…** opens a small form: name, description, and **Share with all admins
  and exporters**.
* After a saved export is loaded, **Save changes** overwrites it, if you are allowed to (see below).
* Click a name in **Saved exports** (top left) to load it into the builder.
* The small **xlsx csv json pdf** links next to each saved export run it immediately and download the file,
  without loading it into the builder.
* **✕** deletes it.

Who sees and changes what:

| | Owner | Other exporters | Admins |
|---|---|---|---|
| Private export | see, change, delete | – | see, change, delete |
| Shared export | see, change, delete | see, run, "Save as new" copy | see, change, delete |

**Bookmarkable downloads:** each saved export has a fixed download address, for example

```
https://timetracker.example.com/analysis/saved/12/export?format=xlsx
```

Opening it (logged in) runs the saved query with the current data and downloads the file. Together with
relative periods, this gives a "last month report" link. The page address `…/analysis?saved=12` opens the
saved export in the builder.

The "last run" time of a saved export is updated whenever it is downloaded this way.

**Note:** saved exports store users, clients, projects and tasks by internal ID. Renaming them is fine. Filters on
items that were deleted later show up as "#ID (deleted)" in the export description.
