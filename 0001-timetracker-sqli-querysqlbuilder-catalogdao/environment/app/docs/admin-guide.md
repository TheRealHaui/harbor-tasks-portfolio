# Admin guide

Admins have the role **ADMIN**. They see two extra menu items, **Users** and **Clients & projects**, and also
have full access to **Analysis & export** (see the [analysis guide](analysis-guide.md)).

## Roles

| Role | Can do |
|---|---|
| `USER` | Track own time, import own entries |
| `EXPORTER` | Analysis view, exports, saved exports |
| `ADMIN` | Manage users, clients, projects, tasks; everything EXPORTER can do; manage all saved exports |

A user can have several roles. Anyone who is logged in can track their own time, whatever the role. Give `USER`
to everyone who records time, so the intent is clear in the user list.

## The first admin

On first start the application creates the user `admin` with the roles ADMIN and USER. The password comes from
`app.bootstrap.admin-password`. If that is empty, it is `change-me-please`, which is also printed in the log on
every start until it is changed. Either way it must be changed at first login.
Create personal admin accounts and stop sharing `admin`. You can deactivate `admin` once another admin exists.

The application always keeps at least one **active** admin. Removing the ADMIN role from, or deactivating, the
last active admin is refused.

## Managing users

**Users** lists all accounts with roles, status and last login.

### Creating a user

1. Fill in the **username** (2–50 characters: letters, digits, `.`, `_`, `-`; not case-sensitive, so `Alice` and
   `alice` are the same user), the **display name** (shown in reports) and optionally an e-mail address.
2. Tick the roles.
3. Leave **Initial password** empty to generate one, or type one (minimum 10 characters).
4. Click **Create user**.

A generated password is shown **once** in a blue box. Give it to the user in a secure way. Every new user must
choose their own password at the first login, including users whose initial password you typed in.

### Editing, deactivating, resetting passwords

* **edit**: change the username, display name, e-mail, roles, or the active flag.
  * **Role changes apply at the user's next login.** Ask the user to log out and in again if it is urgent.
  * You cannot deactivate your own account.
* **Deactivating** blocks future logins. All time entries stay and keep showing up in reports, marked
  "(inactive)" in filter lists. A user who is logged in at that moment keeps the session until it expires (max.
  8 h idle) or they log out. Users are never deleted, so that reports stay complete.
* **reset password**: generates a new temporary password and shows it once. The user must change it at the next
  login. The old password stops working immediately.

## Clients, projects and tasks

The structure is **Client → Project → Task**. Time is always booked on a project; a task is optional.

**Clients & projects** shows everything on one page. Inactive items are hidden; use **show inactive** to see
them.

| Action | How |
|---|---|
| New client | "New client" box at the top |
| Rename / (de)activate client | Edit the name or the *active* box in the client header, then **Save** |
| New project | "New project" row at the bottom of each client |
| Edit project | Change name, code, *billable by default*, *active*, then **Save** |
| New task | "new task" field under the project, then **Add task** |
| Edit task | Change the name or *active*, then **Save** |

Notes:

* Names are unique and not case-sensitive: client names overall, project names within a client, task names
  within a project. Two clients can each have a project called "Website". Reports show such projects as
  "ACME / Website".
* **Code** is a free text field for your accounting or project number. It can be shown in detail exports
  ("Project code").
* **Billable by default** sets the default for new entries on that project. Users can override it per entry.
  Changing the default does not change existing entries.
* **Deactivate instead of delete.** An inactive client, project or task cannot be chosen for new entries. A
  deactivated client makes all its projects unbookable. Existing entries stay valid and can still be edited by
  their owners.
* **Deleting** is only possible for things that were never used:
  * a task without time entries
  * a project without time entries (its tasks are deleted with it)
  * a client without projects
* Renaming changes the name everywhere, including in old entries and reports. JSON import files must use the
  new name.

## Typical setup for a new team

1. Create the clients and their projects (and tasks, if you want that level of detail).
2. Create user accounts with role USER. Give EXPORTER to controlling/accounting staff who need reports.
3. Hand over the temporary passwords.
4. Optionally prepare some saved exports for the exporters (see the analysis guide) and share them.
