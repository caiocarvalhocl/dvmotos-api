# Business rules

## Users and roles

- `ADMIN` manages users. `OPERADOR`, the default for new users, does not.
- Nobody can deactivate their own account.
- An admin cannot change their own role.
- Since only an active admin can demote or deactivate an admin, and never themself, at least one active admin remains. Two admins doing it to each other at the same instant is not guarded against.
