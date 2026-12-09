# Suggested changes from other apps

Another app on the phone, such as an assistant, can suggest a batch of changes: new
transactions, edits to existing ones and deletions. Financisto shows them on a review screen,
where you choose which to apply. Nothing is written until you tap **Apply**. Nothing about any
particular app is built in: the first time an app sends suggestions, Financisto asks whether to
allow it.

## Request

Start the activity **for a result** (`startActivityForResult` or the Activity Result API), so
that Financisto can tell which app is asking. A request that is not for a result is refused.

| | |
| --- | --- |
| Action | `ru.orangesoftware.financisto.action.SUGGEST_CHANGES` |
| Extra | `ru.orangesoftware.financisto.extra.SUGGESTION`: a string holding the JSON below |

```json
{
  "v": 1,
  "id": "3f6c0d8e-…",
  "title": "KBank Visa statement, Nov 2026",
  "changes": [
    {"op": "add", "reason": "Card notification, 3 Nov 12:10",
     "set": {"account": {"id": 3, "name": "KBank Visa"}, "amount": -35000,
             "datetime": 1793682600000, "category": {"id": 12, "name": "Food"},
             "payee": "7-Eleven"}},
    {"op": "edit", "reason": "On the statement",
     "transaction": {"id": 1234, "expect": {"amount": -120000, "datetime": 1793516400000,
                                            "account": {"id": 3, "name": "KBank Visa"},
                                            "payee": "Grab"}},
     "set": {"status": "RC"}},
    {"op": "delete", "reason": "Entered twice",
     "transaction": {"id": 1240, "expect": {"amount": -35000, "datetime": 1793682600000,
                                            "account": {"id": 3, "name": "KBank Visa"}}}}
  ]
}
```

| Field | Meaning |
| --- | --- |
| `v` | `1`. |
| `id` | The caller's id for this batch, at most 100 characters. Returned in the result. Send the same id when sending the same batch again (see [Sending a batch again](#sending-a-batch-again)). |
| `title` | Shown at the top of the review screen, at most 200 characters. Optional. |
| `changes` | 1 to 500 changes, each an `add`, `edit` or `delete`. |
| `reason` | Why the change is suggested, shown under it, at most 500 characters. Optional. |
| `transaction` | For `edit` and `delete`: the transaction's `id` and `expect`, the values the caller saw. |
| `set` | For `add` (required) and `edit` (at least one field): the fields below. |

All text is shown as plain text. It may not contain control characters (a note may contain new
lines) or marks that reorder text on screen. Fields this page does not name are refused, so a
field the caller meant to set is never silently dropped: a malformed change is shown as not
understood, while the rest of the batch can still be applied.

### Fields in `set`

Amounts are in hundredths of the currency unit, signed as Financisto stores them: `amount` is
`from_amount`, negative when money leaves `account`.

| Field | `add` | `edit` | Meaning |
| --- | --- | --- | --- |
| `account` | required | | `{"id", "name"}` |
| `to_account` | for a transfer | transfers only | `{"id", "name"}`; makes the new transaction a transfer |
| `amount` | required, not 0 | | `from_amount`; negative for a transfer |
| `to_amount` | transfers | transfers only | `to_amount`, positive. Optional when both accounts use the same currency (then `-amount`) |
| `original` | | not transfers | `{"currency": "USD", "amount": -1234}`: the amount in the currency of the purchase, signed like `amount`. `currency` is a currency's name (code) in Financisto |
| `datetime` | required | | Milliseconds since the epoch |
| `time_estimated` | | | `true` when the time is a guess; the review screen marks it |
| `category` | | not transfers | `{"id", "name"}`, or `null` for no category. Not the split category |
| `payee` | | | A payee's name, or `null` for none, at most 200 characters. It matches an existing payee ignoring case; a new name creates the payee when the change is applied |
| `note` | | | Text, or `null` for none, at most 1000 characters |
| `status` | | | `"UR"` (unreconciled) or `"RC"` (reconciled) |

An account or category is used only if its `id` exists and its `name` (its own title, not the
path of its parents) matches, ignoring case and surrounding spaces, so an id from an old copy
of the database cannot pick the wrong one. Accounts must be open.

### Edits and deletions

`expect` holds `amount`, `datetime` and `account` (`{"id", "name"}`), and optionally `payee`
(a name or `null`). The change applies only if the transaction still has exactly those values;
otherwise it is shown as changed, with the values the caller saw, and cannot be selected (an
edit can still be opened in the form, to make it by hand). Financisto checks again just before
writing.

Templates, scheduled transactions and the parts of a split cannot be edited or deleted. A split
transaction can be deleted, and its `status`, `note` and `payee` can be edited.

## Review

The screen lists every change as one row with a checkbox, by date: who or what, the date, the
amount. Changes that fail the checks come last, marked "can't apply". Tapping a row opens the
change's page, and swiping moves between pages. A page shows the date and time, the account (or
both accounts of a transfer), the category, payee, note and status, with an edit's old values
struck through before the new ones, and the change's `reason`. From a page, an addition or edit
can be opened in the transaction form, adjusted and saved on its own. **Apply** writes the
selected changes in one database transaction; if any of them fails the checks at that moment,
the screen stays open to show why.

## Result

The activity always returns a result.

- `RESULT_OK` with `ru.orangesoftware.financisto.extra.SUGGESTION_RESULT`, a string:

  ```json
  {"v": 1, "id": "3f6c0d8e-…",
   "results": [{"outcome": "applied", "transaction_id": 5012},
               {"outcome": "skipped"},
               {"outcome": "invalid", "reason": "changed"}]}
  ```

  `results` has one entry for each change, in order. `outcome` is `applied` (with the
  transaction's id; `"edited": true` if the user changed it in the form before saving),
  `skipped` or `invalid` with a `reason`: `changed`, `missing`, `account`, `category`,
  `currency`, `split`, `template` or `invalid`. Reasons are given only once the user has tapped
  Apply; if the screen is closed without applying, every change not applied is `skipped`, so
  the result says nothing about transactions the user chose not to touch.
- `RESULT_CANCELED` with `ru.orangesoftware.financisto.extra.SUGGESTION_ERROR` when the
  request itself was refused: `not_for_result`, `not_allowed` (the user did not allow the app)
  or `invalid` (the JSON does not follow this format; then
  `ru.orangesoftware.financisto.extra.SUGGESTION_ERROR_DETAIL` says what is wrong).

### Sending a batch again

Financisto remembers what it applied of the last 100 batches, by app and `id`. If a batch with
the same `id` and the same number of changes comes again (the answer was lost, or the user
opened the same suggestion twice), the changes already applied show as applied and are not
offered again; their results are `applied` with the same transaction ids.

## Allowed apps

Financisto remembers each allowed app by package name and the SHA-256 of its signing
certificates, so another app cannot use the same name. **Settings → Suggestions from other
apps** lists them and can remove one.
