# Business rules

## Service orders

An order is opened for one client and one of that client's vehicles. Both must be active at that moment, and the order starts as `OPEN`.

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

"Edited" covers the order data and its items.

Completing an order records the completion date. If the entry mileage of the order is higher than the vehicle's current mileage, the vehicle is updated with it.

## Items and totals

Each item is either `SERVICE` (labor) or `PART`, with a description, a quantity of at least 1 and a unit price above zero. The price is the one sent in the request, so it can differ from the product's sale price.

- A `PART` linked to a product takes the quantity out of stock when the item is added. If there is not enough stock, the whole request is rejected.
- A `PART` with no product, and any `SERVICE`, do not touch the inventory.
- Removing an item or cancelling the order puts the parts back in stock.

```
total = services + parts - discount
```

The discount cannot be negative. Updating an order, or adding or removing an item, is rejected if the discount would be larger than services plus parts. An order created with a discount and no items is accepted.

## Inventory

Stock is set when the product is created. Updating the product does not change it; after creation it only changes through service orders or a manual movement:

| Movement     | Effect                                           |
| ------------ | ------------------------------------------------ |
| `IN`         | adds the quantity                                |
| `OUT`        | subtracts the quantity, never below zero         |
| `ADJUSTMENT` | replaces the stock with the quantity (minimum 0) |

Each movement keeps the previous and new quantities, the user and a reason. Movements created by a service order mention its number in the reason.

A product is listed as low stock when it is active and its stock is less than or equal to its minimum stock.

## Registration

| Record   | Required                                      | Unique                                     |
| -------- | --------------------------------------------- | ------------------------------------------ |
| Client   | name                                          | CPF/CNPJ, when filled                      |
| Vehicle  | client, license plate, brand, model           | license plate; chassis number, when filled |
| Product  | name, sale price, stock quantity              | barcode, when filled                       |
| Category | name                                          | name, ignoring case                        |
| User     | name, e-mail, password (6 characters or more) | e-mail                                     |

CPF and CNPJ are stored as `000.000.000-00` and `00.000.000/0000-00`, whatever punctuation was typed. A value that is neither 11 digits nor a 14-character CNPJ is kept as typed, and check digits are not validated.

License plates must be in the old format (`ABC-1234`, hyphen optional) or Mercosul (`ABC1D23`) and are stored in upper case.

Nothing is physically deleted, except service order items. `DELETE` on clients, vehicles, products, categories and users marks the record as inactive, and it can be reactivated. Deactivating a client does not deactivate their vehicles.

## Users and access

There are two roles. `ADMIN` manages users; `OPERADOR`, the default for new users, does not. Everything else is open to both. Any user can read and edit their own profile and change their password.

Inactive users cannot log in or refresh a session.

The first admin is created on startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD`, if that e-mail does not exist yet. Changing the variables later does not change an existing account. The users seeded by the `V1` migration are inserted already disabled and only exist as authors of the sample service orders.

- Nobody can deactivate their own account.
- An admin cannot change their own role.
- Since only an active admin can demote or deactivate an admin, and never themself, at least one active admin remains. Two admins doing it to each other at the same instant is not guarded against.
