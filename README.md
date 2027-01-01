# Economy Master: core engine (not yet an installable mod)
Build and test (JDK 21+): `javac -d out src/economy_master/Core.java test/CoreTest.java && java -cp out CoreTest`

## Done
Money parsing, ledger totals, ROI, payback, item ranking, inventory valuation, chat parsing, ledger save/load.

## Not done
Fabric entrypoint, chat hook, inventory reading, GUI, HUD, server profiles, price book and history, farms, investments, goals, web dashboard, CSV/JSON export, JAR.

## Calculations
net = (sales + income - refunds paid) - (purchases + expenses - refunds received). Transfers are excluded; investment capital is separate.
Ranking profit = units (capped by sell limit) x price - hourly cost x hours. Include travel and selling time in units per hour.

## Server setup
Each chat rule is a whole-line regex with an `amount` group. Anchor it to the server's own message format so player chat cannot fake income.

## Target toolchain (for the mod step, unbuilt)
Minecraft 26.4, Loom 1.19, Gradle 9.8.0, Loader 0.20.1, Java 25, Fabric API 0.169.4+26.4.
Sources: https://fabricmc.net/2026/12/08/264.html and CurseForge. 26.4.x patch releases need their matching Fabric API.
