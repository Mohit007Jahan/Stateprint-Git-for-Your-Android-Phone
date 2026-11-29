# Stateprint — Snapshot Schema & Normalization

## 1. Snapshot Metadata & Lineage
Each snapshot stores:
- `id`: Stable UUID-prefixed identifier (`snap-<uuid>`), never timestamp-only.
- `parentSnapshotId` & `parentStatus` (`LINKED`, `ROOT`, `PARENT_UNAVAILABLE`). Deleting a parent snapshot preserves children and sets `parentStatus = PARENT_UNAVAILABLE`.
- `deviceProfile`: Non-identifying manufacturer, model, product, Android release, SDK level, compatibility signature.
- `schemaVersion` (`1`), `applicationVersion`, `complete` (`true` only when all selected categories finished as `CAPTURED`), `snapshotHash` (SHA-256 of canonical payload JSON).

## 2. Category Coverage Statuses
Every category independently records:
- `CAPTURED`
- `UNAVAILABLE`
- `UNSUPPORTED`
- `FAILED`
- `NOT_SELECTED`

## 3. Canonical Payload Serialization (`SnapshotSerializer`)
- `settings`: Sorted by `(namespace, key, id)` with normalized values (e.g., `0.5x` → `0.5`, `1` → `1.0` for floats).
- `packages`: Sorted by `packageName`.
- `appOps`: Sorted by `(packageName, operationId)`. Category hash omits volatile `observedAt` timestamps so identical modes produce identical hashes.
