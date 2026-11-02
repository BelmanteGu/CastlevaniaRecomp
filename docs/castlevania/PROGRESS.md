# Progress timeline

Dates are 2026. Commit ids are in the `SwitchGamesRecomp` repository, branch `android/stall-0710` (and
`feat/castlevania` before it).

## 05/10: decision and first frames
- Unity IL2CPP on PC (x86 build recompilation) was abandoned; the Switch build was chosen, with the same
  AArch64 -> C++ pipeline already used for Hades, Wonder and Odyssey. Graphics API confirmed as NVN 19.3.16 (not Vulkan).
- Boot reached the title and the main menu (first image in the log).

## 06/10: render, freeze, abort, memory
- Command lists, program binds and shaders replayed: the title renders. Gamma fixed (sRGB window textures into a UNORM
  swapchain).
- Freeze after the title: lost wake-up in `svcWaitProcessWideKey` (the guest mutex word was released before the
  condition variable's "has waiters" word was set).
- Abort: a legitimate `NullReferenceException` in managed code needs exception support. Fix: HLE `__cxa_throw` throws a
  host exception that a wrapper of `il2cpp_runtime_invoke` catches (`--hook-wrap` in the recompiler); `.text`/`.rodata`
  page-aligned so `nn::ro::GetExceptionInfo` works.
- Video: `nn::movie::Decoder` aborts (nvdrv not emulated); stub that reports no tracks and raises the player callbacks.
- Memory 2.4 -> 9 GB in 150 s: the NVN command lists were never dropped (host heap, 40 MB/s). Keep 8192; peak 3.1 GB.
- Frame snapshot tool, RenderDoc dump tool (`rdc_dump.py`) and the Eden oracle set up.
- Water black bands: fixed by the Codex session (uploads + depth mode).

## 07/10: Android
- APK built (1,704 recompiled modules, ~85 min the first time), installed on a Galaxy S23.
- Grey screen at 60 fps. Causes, in the order found: (1) the save folder was empty (first-run path waits forever;
  reproduced on the PC by hiding the save), (2) `guest < kModuleBase` dropped texture structs because the alias region is
  below the modules on Android, so the window texture never resolved.
- The title renders on the phone.

## 08/10: 2D, menus, widescreen, FSR
- `nvnCommandBufferCopyBufferToBuffer` implemented: loading screen, UI and sprites right.
- Two fragment shaders without SPIR-V found by the Settings study; 4 translated so far (and 7 more earlier), 9 left.
- Widescreen: the size table found at `main+0xD37234`, hook + window texture sizes + backbuffer + resize check;
  `NX_DISPLAY_RES=2340x1080`.
- FSR 1 (EASU replacing the scene blit, RCAS in the present) and FXAA 3.11 on the scene, from the Wonder work and the
  CoD2 project.
- A new APK with widescreen, FSR and FXAA on by default on Android; not installed yet (phone disconnected).

## 14/10: the code is lost
- The two `SwitchGamesRecomp` branches were never pushed. Survived: the data pack, the newest APK, this log, the sister
  repositories. Rebuild in BelmanteGu/CastlevaniaRecomp, on Linux.

## 15/10: rebuilt, beyond the original
- Demo on Linux: title over Notre-Dame, menu, loading, bats fixed (texture-array layers), video skipped.
- Full game (the user's dump + update 1.1.0) on Linux: the 3D boat cutscene and the dialogue, ~50 fps, with the game's
  own exception handlers (landing pads).
- Android APK of the full game with an on-device NSP + keys importer (not yet run on the phone).
- Day by day, with commit ids: [../../PROGRESS.md](../../PROGRESS.md).

## Method that worked
1. Make the symptom a number (a counter, a health report, a snapshot) before theorising.
2. A table "what is right vs what is wrong" and one decisive test per hypothesis, written before running.
3. An emulator with the same data (Eden) as an oracle: diff draw lists, vertices, uniforms, textures.
4. One study at a time, short reports, documentation per fix.

## 2026-11-01: versão 1.0, bloqueio por assinatura e home no design system compartilhado

- **Versão 1.0** (código 7), APK `Castlevania-1.0-arm64-<variante>.apk`; bloqueio por assinatura: `docs/castlevania/SIGNATURE-BLOCK.md`.
- **Home na biblioteca compartilhada** (`io.github.belmantegu.ds`, copiada do Diablo3: mesma `HomeScreen`/`HomeUi`/`DsDialog`/`Notice` do Street, Diablo III, CoD2 e Shinobi, layout split-right). O visual do Castlevania é só `GameTheme.castlevania()` (o azul do launcher antigo virou vinho/vermelho; ouro no acento), o `logo.png`, o `background.jpg` e o `ChannelsGroup`/`VideoBackground` do Shinobi. `LauncherActivity` reescrita sobre ela mantendo a lógica (ImportJob, estados, detalhes, driver, assinatura).
- **O `ds` antigo** (recuperado do launcher original) passou a `io.github.belmantegu.dsold` e segue servindo Opções, Drivers, Feedback e o editor de layout (também recoloridos de azul para vermelho em `CastlevaniaTheme`). Migrar essas telas para o ds novo (OptionsEngine + manifest JSON, como o Street) é o passo seguinte; depois o `dsold` sai.
- **Build:** o manifesto leva o id do app como `package` (antes só `--rename-manifest-package`), para a tabela de recursos ter o mesmo nome do app: o `DsText` da biblioteca nova busca strings por `getPackageName()`; `R.java` continua no pacote das fontes (`--custom-package`).
- Verificado no S23 (SM-S911B, sem dados do jogo): home, diálogo de importação e Opções abrem sem erro. Não verificado: estado "Jogo pronto" (com os canais na home), importação real, jogar, S23 FE.
