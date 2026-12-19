---
title: Installation
description: Put RexBattlePass on a server.
sidebar:
  order: 1
---

1. Put the RexBattlePass jar in `plugins/`
2. Restart the server
3. Edit `config.yml`, `seasons.yml` and `challenges.yml` in `plugins/RexBattlePass/`
4. Run `/bp reload`

The default `seasons.yml` has a 50-tier season that repeats every 30 days, so the pass works from the first start.

Changing the `storage` section needs a restart. Everything else reloads with `/bp reload`.
