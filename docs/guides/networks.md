---
title: Networks and MySQL
description: One battle pass across several servers.
sidebar:
  order: 2
---

Set `storage.type: mysql` on every server and point them at the same database. Use the same `seasons.yml` everywhere.

- Claims are unique rows in the database. A reward claimed on one server can't be claimed again on another.
- XP is saved as an amount to add, never as a total to write over, so two servers can never undo each other's XP.
- `storage.sync-seconds` reads XP and premium back for online players, so XP given on another server or by a store shows up without a relog.
- `storage.join-load-delay-ticks` waits a moment after a join, so the server the player came from can finish saving.
