# Business rules

Every business rule of the API is recorded here. A change that adds or alters a rule updates this file in the same pull request.

## Records

| Record   | Required                                   | Unique                                     |
| -------- | ------------------------------------------ | ------------------------------------------ |
| Client   | name                                       | CPF/CNPJ, when filled                      |
| Vehicle  | client, license plate, brand, model        | license plate; chassis number, when filled |
| Product  | name, sale price, stock quantity           | barcode, when filled                       |
| Category | name                                       | name, ignoring case                        |
| User     | name, e-mail, password (on creation)       | e-mail                                     |

Uniqueness also counts inactive records.

Nothing is physically deleted, except service order items. Clients, vehicles, products, categories and users are marked as inactive and can be reactivated, both through `PATCH /{resource}/{id}/toggle-status`. Deactivating a record does not change the records linked to it: a client's vehicles and a category's products stay active.

## Clients

CPF and CNPJ are stored as `000.000.000-00` and `00.000.000/0000-00`, whatever punctuation was typed. A value that is neither 11 digits nor a 14-character CNPJ is kept as typed. Check digits are not validated.

## Vehicles

License plates must be in the old format (`ABC-1234`, hyphen optional) or Mercosul (`ABC1D23`). They are stored in upper case and without the hyphen.

A vehicle cannot be registered for or transferred to an inactive client. A vehicle that already belongs to one can still be edited.

A vehicle can be transferred to another client, even with unfinished orders. Orders already opened keep the previous client and can still be edited.

The current mileage cannot be negative. Editing the vehicle can set any value, including a lower one.

## Products and categories

The sale price is above zero. The cost price is optional, cannot be negative and is not compared with the sale price.

The stock and minimum stock cannot be negative. The minimum stock defaults to 0 and the unit to `UN`. The category is optional and may be inactive.

## Inventory

Stock is set when the product is created. Updating the product does not change it; after creation it only changes through service orders or a manual movement, which is also accepted for an inactive product:

| Movement     | Effect                                           |
| ------------ | ------------------------------------------------ |
| `IN`         | adds the quantity, which must be above zero      |
| `OUT`        | subtracts the quantity, never below zero         |
| `ADJUSTMENT` | replaces the stock with the quantity (minimum 0) |

Each movement keeps the previous and new quantities, the user and an optional reason. Movements created by a service order are linked to it and mention its number in the reason. Simultaneous changes to the same product are applied one at a time, so stock cannot be sold twice.

A product is listed as low stock when it is active and its stock is less than or equal to its minimum stock.

## Service orders

An order is opened for one client and one of that client's vehicles. Both must be active at that moment. The order starts as `OPEN` and records the user who opened it.

```mermaid
stateDiagram-v2
    [*] --> OPEN
    OPEN --> IN_PROGRESS
    OPEN --> CANCELLED
    IN_PROGRESS --> WAITING_PARTS
    IN_PROGRESS --> COMPLETED
    IN_PROGRESS --> CANCELLED
    WAITING_PARTS --> IN_PROGRESS
    WAITING_PARTS --> CANCELLED
    COMPLETED --> [*]
    CANCELLED --> [*]
```

| Status          | Can be edited | Meaning                                       |
| --------------- | ------------- | --------------------------------------------- |
| `OPEN`          | yes           | registered, work not started                  |
| `IN_PROGRESS`   | yes           | being worked on                               |
| `WAITING_PARTS` | no            | paused; go back to `IN_PROGRESS` to change it |
| `COMPLETED`     | no            | finished, status is final                     |
| `CANCELLED`     | no            | abandoned, status is final                    |

"Edited" covers the order data and its items. Updating the order changes client, vehicle, entry mileage, notes and discount; items are added and removed one by one.

The vehicle must belong to the client when the order is opened and whenever either of them is changed. An order keeps both if the vehicle is transferred later. A client or vehicle that became inactive can stay on an order that already has it, but an inactive one cannot be newly chosen.

The entry mileage is optional and cannot be negative. Completing an order records the completion date, and if the entry mileage is higher than the vehicle's current mileage, the vehicle is updated with it.

An order can be completed with no items (under review in issue #40).

## Items and totals

Each item is either `SERVICE` (labor) or `PART`, with a description, a quantity of at least 1 (1 when omitted) and a unit price above zero. The price is the one sent in the request, so it can differ from the product's sale price.

- A `PART` linked to a product takes the quantity out of stock when the item is added. The product must be active. If there is not enough stock, the whole request is rejected.
- A `PART` with no product, and any `SERVICE`, do not touch the inventory. A product sent with a `SERVICE` is ignored.
- Removing an item or cancelling the order puts the parts back in stock. A cancelled order keeps its items and totals.

```
item total  = quantity × unit price
order total = services + parts - discount
```

The totals are calculated by the API. The discount cannot be negative. Updating an order, or adding or removing an item, is rejected if the discount would be larger than services plus parts. An order created with a discount and no items is accepted.

## Users and access

There are two roles. `ADMIN` manages users; `OPERADOR`, the default for new users, does not. Everything else is open to both.

E-mails are stored in lower case. Passwords have at least 6 characters. The name has 3 to 100 characters, both on creation and on every edit, by the user or by an admin. Spaces at its start and end are removed before it is checked and stored.

Any user can read and edit their own name and e-mail and change their password, which requires the current one. A role sent in that request is ignored for an operator and rejected for an admin who sends a different one. An admin can set a new password for any user without knowing the current one.

- Nobody can deactivate their own account.
- An admin cannot change their own role.
- Since only an active admin can demote or deactivate an admin, and never themself, at least one active admin remains. Two admins doing it to each other at the same instant is not guarded against.

The first admin is created on startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD`, if that e-mail does not exist yet. Changing the variables later does not change an existing account. The users seeded by the `V1` migration are inserted already disabled and only exist as authors of the sample service orders.

## Sessions

Login returns an access token, valid for 24 hours, and a refresh token, valid for 7 days. Each token only works for its own purpose. Refreshing issues a new access token and keeps the same refresh token, so it does not extend the 7 days.

- Inactive users cannot log in or refresh, and their current access token stops working on the next request.
- Changing a user's e-mail ends their sessions, because tokens identify the user by e-mail.
- Changing a password does not end existing sessions.
- There is no logout on the server.

## Search and counts

| List           | Searches by                                  |
| -------------- | -------------------------------------------- |
| Clients        | name, CPF/CNPJ, phone                        |
| Vehicles       | license plate, brand, model                  |
| Products       | name, barcode                                |
| Categories     | name                                         |
| Users          | name, e-mail                                 |
| Service orders | client name, license plate, vehicle model    |

Lists include inactive records unless filtered. Lookups by barcode or plate also find inactive records; the list of a client's vehicles returns only active ones unless `includeInactive=true` is sent, which returns all of them with their `active` flag. The client and vehicle counts include only active records. A category shows how many active products it has, while a client's vehicle total includes inactive vehicles.
