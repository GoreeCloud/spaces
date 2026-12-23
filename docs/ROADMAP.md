# Roadmap

There are no dates. A phase is finished only when its exit criteria have been tested.

| Phase | Scope | Status | Exit criteria |
| --- | --- | --- | --- |
| 0. Foundation | Profile setup, ownership checks, build and test automation | Done on an emulator; [threat model](THREAT%20MODEL.md) written | Clean build, setup through Android's consent screens on a disposable emulator, and a threat model |
| 1. Everyday use | Install, copy, launch, freeze, pause and remove apps, including split APKs | In progress | Separate data, reliable state after a restart, clear deletion warnings |
| 2. Design | GoreeCloud UI, first-run setup, tips, support | In progress: the founder's chosen design is built | TalkBack, large text, keyboard and different screen sizes tested |
| 3. Signature features | Freeze Engine, SpaceBridge, SpaceGraph and the others | Not started | Each one has consent, a record of what happened, and recovery |
| 4. Advanced access | Android Access, Launcher, secondary users | Not started | Explicit permission, easy removal, tested on real phones |
| 5. Ecosystem | GoreeCloud platform systems, command line, optional sync | Not started | Each connection tested, with an offline fallback |
| 6. Release | Signing, distribution, compatibility and recovery | Not started | Every release gate has evidence |

## Release gates

- The approved Spaces icon, checked in a real launcher on a phone. The founder approved it on December 23, 2026; the source is in [brand-assets](https://github.com/GoreeCloud/brand-assets/tree/main/products/spaces).
- Every required check passes on the exact commit.
- A release signing key. Current builds use a development signature.
