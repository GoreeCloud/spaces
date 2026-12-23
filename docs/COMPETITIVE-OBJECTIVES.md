# Competitive objectives

These are goals, not claims. Spaces has not been compared side by side with any of these apps, and no code has been taken from them.

**References:** [Shelter](https://github.com/PeterCxy/Shelter), [Island](https://github.com/oasisfeng/island), [Insular](https://gitlab.com/secure-system/Insular), [Test DPC](https://github.com/googlesamples/android-testdpc), Samsung Secure Folder and Android Private Space.

| Goal | How it will be measured | Today |
| --- | --- | --- |
| Never take over an existing profile | Setup is refused when another profile or administrator is present | Tested on an emulator with an existing profile |
| Installs stay blocked unless you ask | The block is confirmed on again after every install, cancel and time limit | Tested on an emulator, without a real install |
| You can see what you are installing | Details and SHA-256 shown before Android's installer opens | The checks are tested on an emulator; the screen is not |
| Frozen apps keep their data and never get lost | Same list and same data after freeze, restart and update | Freeze and thaw tested, restart not tested |
| Honest about isolation | Every claim matches something Android enforces | The Isolation Inspector is planned |
| Works across phone makers | Published results for each device and Android version | No physical phone tested |
