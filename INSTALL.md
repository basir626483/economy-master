# Build and install (Minecraft 26.4)
Build: install JDK 25 and Gradle 9.9.4, then run `gradle build` inside `fabric`. The JAR appears in `fabric/build/libs`.
Or upload this whole folder (including `.github`) to a GitHub repository, open Actions, run "build" and download the artifact.

Install: Fabric Loader 0.20.1, then put Fabric API 0.169.4+26.4 and the JAR in `.minecraft/mods`.

Configure: start once, edit `.minecraft/config/economy_master/rules.tsv` (a real tab after the type), restart.
H toggles the HUD. The HUD and tracking work on multiplayer servers only.
Types: SALE, INCOME, PURCHASE, EXPENSE, INVESTMENT, REFUND_RECEIVED, REFUND_PAID, TRANSFER.
