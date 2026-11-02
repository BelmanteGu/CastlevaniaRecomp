# Bloqueio por assinatura (Castlevania)

> Last Updated: 2026-11-01  
> Maintained by: BelmanteGu

Porte do guia do Castle Crashers (`Jogos2D/CastleCrashersRecomp/docs/BLOQUEIO_ASSINATURA_PADRAO.md`) e do CoD2. Se o APK for editado e assinado de novo com outra chave, o app mostra a tela "App modificado" e **não abre o jogo**. Limite: quem editar o APK também pode remover as checagens; isto barra reassinatura simples, não engenharia reversa.

## Onde está

| Peça | Arquivo |
|---|---|
| Checagem Java (1ª, ao abrir o app) | `LauncherActivity.onCreate`, logo depois do `super.onCreate`, com `finish()` |
| Checagem Java (2ª) | início de `GameActivity.onCreate`; mata o processo `:game` (a tela roda em `:block`) |
| Checagem nativa (fail-closed, `_Exit(78)`) | `runtime/src/sig_guard.cpp`, `JNI_OnLoad` de `libcastlevania.so` **e** de `libnximport.so` (o importador) |
| Esperado (XOR de dois vetores, nunca em tela nem em log) | gerado por `tools/gen_sig_expected.py` em `runtime/src/sig_expected.h` e `SigExpected.java` |
| Tela | `BlockActivity` (processo `:block`) + `BlockView`; a assinatura **atual** no rodapé com `CC-SIG-01` |
| Logos | só na tela de bloqueio (`ChannelPlates` + `ChannelUi`, `res/drawable-nodpi/channel_*.jpg`). **Sem logos dentro do jogo** |

Não há `BootActivity` neste app: a porta de entrada é a `LauncherActivity`. O `GameActivity` é um `NativeActivity` (não SDL); a `libcastlevania.so` é carregada por `System.loadLibrary` no `static {}` dele, então o `JNI_OnLoad` roda antes do `onCreate`. As bibliotecas de driver (`libcastleprobe`, `libhook_impl` etc.) vêm prontas de um APK antigo do dono e **não** têm a checagem (não são compiladas aqui).

## Chave

A chave oficial é a **de debug desta máquina** (`~/.android/debug.keystore`, alias `androiddebugkey`, senha `android`), certificado SHA-256 `C7:82:C1:84:CA:18:85:8C:51:26:DA:31:2E:29:66:DD:B4:45:DD:B1:3E:4E:95:15:38:86:F6:84:DB:14:27:CB` (público: serve para conferir um APK com `apksigner verify --print-certs`). É a assinatura dos APKs que já estavam nos celulares (conferida em `castlevania-full-desbloqueado-anterior.apk`), então o APK novo instala **por cima**, sem apagar saves nem o jogo.

`private/signing/app.jks` é a cópia dela, com `signing.properties`; `teste_bloqueio.jks` (+ `teste_bloqueio.properties`) é a "outra" chave da demonstração. Tudo em `private/` (ignorado pelo git; `*.jks`, `*.keystore` e `signing.properties` também). **Faça backup** de `~/.android/debug.keystore` e de `private/signing/` (as cópias estão em `~/Downloads/Assinaturas-Recomp`). Se a chave mudar: `python3 tools/gen_sig_expected.py` e recompile a biblioteca.

## Gerar os APKs

```sh
tools/build_castlevania_apk.sh lib importer                 # as bibliotecas (a nativa muda quando o esperado muda)
VARIANT=desbloqueado tools/build_castlevania_apk.sh apk      # private/apk/Castlevania-1.0-arm64-desbloqueado.apk (o certo)
VARIANT=bloqueio     tools/build_castlevania_apk.sh apk      # private/apk/Castlevania-1.0-TESTE-bloqueio.apk (outra chave, id ...full.teste, sem shaders)
```

O nome leva a versão do manifesto (`versionName` 1.0, `versionCode` 7; antes 0.6.0 / 6). O script assina com o `signing.properties` de `private/signing` e imprime o certificado.

## Verificado

Ver a seção "Teste em aparelho" no fim deste arquivo (preenchida depois dos testes).
