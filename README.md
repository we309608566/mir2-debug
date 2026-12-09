# MIR2 Source Research Workspace

This repository is the dedicated research workspace. Original source repositories remain read-only.

## Automated inventory

GitHub Actions runs every two hours and can also be started manually from the Actions tab. It inventories the pinned source revision:

- Repository: `legend176/LegendOfMir2_VC`
- Commit: `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`

The workflow records file paths, Git Blob SHA values, a ten-file next-batch queue, and audit/progress documents under `research/`.

## Accuracy rules

- Inventory is not reading.
- Reading is not understanding.
- Understanding is not proof of independent reproduction.
- The inventory script never marks a file complete or understood.
- Audit progress must be updated only after actual source review and evidence capture.
- This workflow does not call a paid model API or perform unattended AI reasoning.
