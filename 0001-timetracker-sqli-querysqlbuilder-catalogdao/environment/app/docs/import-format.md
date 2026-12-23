# JSON import format

The file is UTF-8 JSON. It is either an object with an `entries` array, or just the array:

```json
{ "entries": [ { ... }, { ... } ] }
```

```json
[ { ... }, { ... } ]
```

## Entry fields

| Field | Type | Required | Description |
|---|---|---|---|
| `date` | string `yyyy-MM-dd` | yes | Day the work was done |
| `start` | string `HH:mm` | with `end` | Start time, for example `09:00` or `9:00` |
| `end` | string `HH:mm` | with `start` | End time, must be after `start` on the same day |
| `duration` | string | alternative | `1:30`, `1.5`, `1,5`, `1h30m`, `90m` |
| `durationMinutes` | integer | alternative | Duration in minutes |
| `client` | string | yes | Client name (case-insensitive) |
| `project` | string | yes | Project name within that client (case-insensitive) |
| `task` | string | no | Task name within that project (case-insensitive) |
| `description` | string | no | Max. 1000 characters |
| `billable` | boolean | no | Default: the project's "billable by default" setting |

Each entry needs **either** `start` + `end` **or** one of `duration` / `durationMinutes`. If start, end and a
duration are all given, the duration must match the times.

**Unknown fields are errors.** A typo like `"descripton"` is rejected and not silently ignored, so no data gets
lost.

## Limits

* At most 5000 entries per file (`app.import.max-entries`) and 5 MB file size.
* At most 100 errors are reported. Checking stops after that.

## Validation

All entries are validated in one database transaction. If any entry is invalid, the transaction is rolled back
and nothing is stored. The checks are the same as for manual entries:

* the client/project/task exists, and the project and task are active
* the end is after the start, the duration is between 1 second and 24 hours
* the date is not more than one month in the future and not before 2000-01-01
* no overlap with your existing entries with times, or with earlier entries in the same file

## Converting from a spreadsheet

Export the sheet as CSV and convert it, for example with Python:

```python
import csv, json
rows = csv.DictReader(open("hours.csv", encoding="utf-8"))
entries = [{"date": r["Date"], "duration": r["Hours"], "client": r["Client"],
            "project": r["Project"], "description": r["Text"]} for r in rows]
json.dump({"entries": entries}, open("hours.json", "w", encoding="utf-8"), ensure_ascii=False, indent=2)
```

Then use **Only check, don't save** first.
