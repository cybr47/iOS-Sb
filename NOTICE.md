# Third-party notices

- The [libxposed API](https://github.com/libxposed/api) and [libxposed Service](https://github.com/libxposed/service) use Apache License 2.0. The API is used at compile time. The service and its interface are app dependencies.
- The [Gradle Wrapper](https://github.com/gradle/gradle) uses Apache License 2.0. The wrapper scripts retain upstream notices and the wrapper JAR matches Gradle's published checksum.
- [JUnit 4](https://github.com/junit-team/junit4) is used for build-time unit tests.
- [Iconify](https://github.com/Mahmud0808/Iconify), Copyright (C) Mahmud0808 and contributors, GPL-3.0. Versions up to 0.4.8 reproduced the battery paths of Iconify's `LandscapeBatteryiOS15`. Version 0.5.0 replaced them with its own drawing. iBar remains licensed under GPL-3.0; see [LICENSE](LICENSE).
- Apple, iPhone and iOS are trademarks of Apple Inc. The status icons are drawn in code for this project from measurements of iOS 16. No Apple files, fonts or path data are included.
- Samsung, Galaxy and One UI are trademarks of Samsung Electronics Co., Ltd. The optional One UI 6 battery (`SamsungSpec`, from 0.7.0) contains three path strings copied verbatim from the `stat_sys_battery_over_95`, `stat_sys_battery_under_15` and `stat_sys_battery_charging` vector drawables of Samsung's One UI 6 SystemUI. Those paths are Samsung's work, are not covered by this project's GPL-3.0 licence, and are included at the maintainer's choice. No other Samsung files, fonts or path data are included.

[Apache License 2.0 text for the listed dependencies](licenses/Apache-2.0.txt)
