package io.github.belmantegu.castlevaniarecomp;

/* loaded from: classes.dex */
final class OptionsText {
    private static final String[][] TABS = {new String[]{"image", "Image", "Imagem", "Resolution, upscale and filters", "Resolução, ampliação e filtros"}, new String[]{"perf", "Performance", "Desempenho", "Frame rate, GPU and memory", "Taxa de quadros, GPU e memória"}, new String[]{"controls", "Controls", "Controles", "Touch buttons", "Botões de toque"}, new String[]{"driver", "GPU driver", "Driver de GPU", "System or Turnip", "Sistema ou Turnip"}, new String[]{"audio", "Sound", "Som", "Game audio", "Áudio do jogo"}, new String[]{"data", "Data & files", "Dados e arquivos", "Game data, space, caches", "Dados do jogo, espaço, caches"}, new String[]{"diag", "Diagnostics", "Diagnóstico", "FPS counter, logs, report", "Contador de fps, logs, relatório"}, new String[]{"about", "About", "Sobre", "Language, version, credits", "Idioma, versão, créditos"}};
    private static final String[][] ROWS = {new String[]{"handheld", "Console mode", "Modo do console", "Handheld: the game renders for 720p, like the Switch in your hands (lighter, more fps, cooler). Docked: it renders for 1080p, like the Switch on a TV (sharper, heavier on the GPU).", "Portátil: o jogo desenha para 720p, como o Switch na mão (mais leve, mais fps, esquenta menos). TV: desenha para 1080p, como o Switch na TV (mais nítido, mais pesado para a GPU)."}, new String[]{"render_height", "Internal resolution", "Resolução interna", "Height, in lines, of the picture the game draws (the width follows the phone); it is stretched to the screen. Default: 360 (30 fps on a Galaxy A32). 144 and 240 are for tests. Fewer lines = more frames per second.", "Altura, em linhas, da imagem que o jogo desenha (a largura segue o aparelho); ela é esticada para a tela. Padrão: 360 (30 fps no Galaxy A32). 144 e 240 são para testes. Menos linhas = mais quadros por segundo."}, new String[]{"scene_scale", "Scene scale", "Escala da cena", "How much of the internal picture the 3D scene uses before the upscale (the interface is not scaled).", "Quanto da imagem interna a cena 3D usa antes da ampliação (a interface não é reduzida)."}, new String[]{"fsr", "FSR 1 (AMD)", "FSR 1 (AMD)", "Upscales with EASU and sharpens with RCAS. Costs GPU time: on the Galaxy S23 at 720p it ran slower; worth it with a low internal resolution.", "Amplia com EASU e afia com RCAS. Custa tempo de GPU: no Galaxy S23 a 720p ficou mais lento; vale com resolução interna baixa."}, new String[]{"fsr_sharpness", "FSR sharpness", "Nitidez do FSR", "How much RCAS sharpens: 0 is the sharpest, 2 the softest.", "Quanto o RCAS afia: 0 é o mais nítido, 2 o mais suave."}, new String[]{"fxaa", "FXAA", "FXAA", "Cheap anti-aliasing on the scene (the interface is not smoothed). On by default on Android (costs little).", "Antisserrilhado barato na cena (a interface não é suavizada). Ligado por padrão no Android (custa pouco)."}, new String[]{"display_res", "Screen size the game is told", "Tamanho de tela informado ao jogo", "Default: the phone's own aspect. Original 16:9 gives the game back the Switch's size table.", "Padrão: a proporção do próprio aparelho. 16:9 original devolve ao jogo a tabela de tamanhos do Switch."}, new String[]{"render_scale", "Window scale", "Escala da janela", "Scales the render window against the screen before the internal resolution above caps it.", "Escala a janela de desenho contra a tela antes de a resolução interna acima limitá-la."}, new String[]{"fps_cap", "Frame rate limit", "Limite de FPS", "Spaces the frames at a fixed period. A steady 40 can feel better than 30-46 swinging. No limit: the game's own pace.", "Espaça os quadros num período fixo. Um 40 estável pode parecer melhor que 30-46 oscilando. Sem limite: o ritmo do jogo."}, new String[]{"native", "Native ARM64", "ARM64 nativo", "Runs the game's own ARM64 code directly on the phone's CPU (much faster). Recompiled is the fallback if something breaks. Applies at the next start of the game.", "Roda o código ARM64 do próprio jogo direto na CPU do celular (bem mais rápido). Recompilado é a alternativa se algo quebrar. Vale na próxima abertura do jogo."}, new String[]{"frameskip", "Frameskip", "Frameskip", "The game keeps its speed but only 1 frame in 2 (or 3) is drawn: less GPU work, choppier picture. For weak GPUs.", "O jogo mantém a velocidade, mas só 1 quadro a cada 2 (ou 3) é desenhado: menos trabalho para a GPU, imagem menos fluida. Para GPUs fracas."}, new String[]{"pipelined", "GPU submits in flight", "Envios à GPU em paralelo", "How many GPU submits stay in flight. 0 is synchronous (slower on the S23, for comparison); 2 is the measured default.", "Quantos envios à GPU ficam em voo. 0 é síncrono (mais lento no S23, serve para comparar); 2 é o padrão medido."}, new String[]{"gpu_turbo", "GPU turbo", "Turbo da GPU", "Keeps the Adreno GPU clock high. Hotter and more battery; the game waits less for the GPU. Off by default; Qualcomm phones only.", "Mantém o clock da GPU Adreno alto. Mais quente e mais bateria; o jogo espera menos pela GPU. Desligado por padrão; só em celulares Qualcomm."}, new String[]{"mem_limit", "Memory limit", "Limite de memória", "The game's own guard acts past this RAM use. Automatic is 60% of the phone's RAM. Too low closes the game.", "A proteção do próprio jogo age acima deste uso de RAM. Automático é 60% da RAM. Baixo demais fecha o jogo."}, new String[]{"affinity", "CPU cores", "Núcleos da CPU", "Where the game and replay threads run. 3 is Castlevania's default (game on the big core, replay on the middle ones).", "Onde rodam as threads do jogo e do replay. 3 é o padrão do Castlevania (jogo no núcleo grande, replay nos médios)."}, new String[]{"chunk_draws", "Draws per submitted part", "Draws por parte enviada", "How many draws go in each part sent early to the GPU. 0 sends one part per frame.", "Quantos draws entram em cada parte enviada cedo à GPU. 0 envia uma parte por quadro."}, new String[]{"swapchain", "Swapchain images", "Imagens da swapchain", "How many images the game asks the system for (the phone may give more). Fewer = less memory, maybe more waiting.", "Quantas imagens o jogo pede ao sistema (o aparelho pode dar mais). Menos = menos memória, talvez mais espera."}, new String[]{"chunk_barriers", "Barriers between parts", "Barreiras entre partes", "full is the default; light drops some host barriers; none is only for measuring and can flicker or break meshes.", "full é o padrão; light tira algumas barreiras de host; none é só para medir e pode piscar ou estragar malhas."}, new String[]{"pipeline_cache", "Pipeline cache", "Cache de pipelines", "On keeps the compiled GPU pipelines on disk so later starts stutter less. Off is for bisecting a problem.", "Guarda no disco os pipelines de GPU compilados para as próximas aberturas engasgarem menos. Desligado serve para investigar."}, new String[]{"touch_show", "On-screen buttons", "Botões na tela", "Hidden, only the menu button stays and touch no longer plays; a controller works as always.", "Ocultos, só o botão de menu fica e o toque deixa de jogar; o controle funciona como sempre."}, new String[]{"opacity", "Buttons opacity", "Opacidade dos botões", "10% to 100%", "De 10% a 100%"}, new String[]{"size", "Button size", "Tamanho dos botões", "50% to 160%, in steps of 5", "De 50% a 160%, de 5 em 5"}, new String[]{"layout", "Edit the buttons", "Editar os botões", "Drag, resize and set the opacity of each one", "Arraste, mude o tamanho e a opacidade de cada um"}, new String[]{"mirror", "Left-handed layout", "Layout para canhoto", "Mirrors every button across the middle of the screen", "Espelha todos os botões pelo meio da tela"}, new String[]{"resetlayout", "Restore the default layout", "Restaurar o layout padrão", "Every button back to its place and size", "Cada botão volta ao lugar e tamanho originais"}, new String[]{"controls_mode", "Button drawing", "Desenho dos botões", "App art is drawn by the app; plain circles are the runtime's own, a fallback if the app layer fails on your phone.", "Arte do app é desenhada pelo aplicativo; círculos simples são os do runtime, um recurso se a camada do app falhar."}, new String[]{"driver", "Driver in use", "Driver em uso", "The system driver is the default. A custom one (Turnip) is tested before it is used and applies at the next start of the game", "O do sistema é o padrão. Um personalizado (Turnip) é testado antes de ser usado e vale na próxima abertura do jogo"}, new String[]{"driver_download", "Download a driver", "Baixar driver", "Turnip packages from public GitHub repositories, verified and tested before use", "Pacotes Turnip de repositórios públicos do GitHub, verificados e testados antes do uso"}, new String[]{"driver_import", "Import a driver (.zip)", "Importar driver (.zip)", "An AdrenoTools package: meta.json and the driver's .so. Checked before it is kept", "Um pacote AdrenoTools: meta.json e o .so do driver. Verificado antes de ser guardado"}, new String[]{"driver_test", "Test the driver", "Testar o driver", "Tries the driver in use in a separate process", "Testa o driver em uso em um processo separado"}, new String[]{"gpu_info", "This phone", "Este aparelho", "Custom drivers work on Qualcomm Adreno only; applies at the next start of the game", "Drivers personalizados só funcionam em Qualcomm Adreno; vale na próxima abertura do jogo"}, new String[]{"mute", "Mute", "Sem som", "Turns the game's audio off completely.", "Desliga por completo o áudio do jogo."}, new String[]{"state", "Game data", "Dados do jogo", "", ""}, new String[]{"space", "Free space", "Espaço livre", "In the storage where the game is", "No armazenamento onde o jogo está"}, new String[]{"import", "Import the game data", "Importar os dados do jogo", "Pick Castlevania-data.zip (made from your own copy of the game); read straight from the file", "Escolha o Castlevania-data.zip (feito da sua própria cópia do jogo); lido direto do arquivo"}, new String[]{"save_export", "Export the saves", "Exportar os saves", "", ""}, new String[]{"save_import", "Import saves", "Importar saves", "", ""}, new String[]{"wipe", "Delete the imported data", "Apagar os dados importados", "Removes analysis, extract and spirv. Saves and config.txt stay; you import the .zip again", "Remove analysis, extract e spirv. Os saves e o config.txt ficam; é preciso importar o .zip de novo"}, new String[]{"clearcache", "Clear the pipeline cache", "Limpar o cache de pipelines", "Deletes pipelines_*.bin; it is rebuilt as you play (some stutter at first)", "Apaga os pipelines_*.bin; é refeito enquanto você joga (algum engasgo no começo)"}, new String[]{"fps_mode", "FPS counter", "Contador de FPS", "Over the game: Simple (fps) or Full (also frame time, bars, size, RAM, battery). Also in the pause menu.", "Sobre o jogo: Simples (fps) ou Completo (também tempo de quadro, barras, tamanho, RAM, bateria). Também no menu de pausa."}, new String[]{"fps_pos", "Counter position", "Posição do contador", "Which top corner holds the counter", "Em qual canto superior fica o contador"}, new String[]{"present_breakdown", "Present timings", "Tempos do present", "One line per 60 frames in nx.log with acquire, record, submit, fence and queue present.", "Uma linha por 60 quadros no nx.log com acquire, record, submit, fence e queue present."}, new String[]{"frame_pctl", "Frame percentiles", "Percentis de quadro", "Every 600 frames: p50/p90/p99/max and the share above 20/25/33 ms.", "A cada 600 quadros: p50/p90/p99/máximo e a parcela acima de 20/25/33 ms."}, new String[]{"replay_stages", "Replay stages", "Etapas do replay", "Where the replay's time goes (state, draws, targets, copies).", "Onde vai o tempo do replay (estado, draws, alvos, cópias)."}, new String[]{"acquire_log", "Acquire log", "Registro de acquire", "How many acquires passed 4 ms in each 60-frame window.", "Quantos acquires passaram de 4 ms em cada janela de 60 quadros."}, new String[]{"reportview", "Report", "Relatório", "The phone, versions, memory, screen, settings and the last lines of the log, on screen. Copy, save or share from there", "Aparelho, versões, memória, tela, ajustes e as últimas linhas do log, na tela. Copie, salve ou compartilhe de lá"}, new String[]{"diag", "Save diagnostics", "Salvar diagnóstico", "A .zip with the phone, settings and recent logs (no game data), to attach to a bug report", "Um .zip com aparelho, ajustes e logs recentes (sem dados do jogo), para anexar a um relato de bug"}, new String[]{"logpath", "Logs on the phone", "Logs no celular", "nx.log (this run) and nx.log.prev (the previous one) in the game's folder; tap to see the path", "nx.log (esta execução) e nx.log.prev (a anterior) na pasta do jogo; toque para ver o caminho"}, new String[]{"report", "Share a report", "Enviar um relatório", "Optional; you review it first", "Opcional; você revisa antes"}, new String[]{"reportdel", "Delete my reports", "Apagar meus envios", "Asks the server to remove what this phone sent", "Pede ao servidor para remover o que este aparelho enviou"}, new String[]{"consent", "Reports permission", "Permissão de relatórios", "Agreed once, undo any time. Nothing is ever sent on its own", "Concordado uma vez, desfaça quando quiser. Nada é enviado sozinho"}, new String[]{"lang", "App language", "Idioma do aplicativo", "Automatic follows Android. Applies at once", "Automático segue o Android. Vale na hora"}, new String[]{"advanced", "Advanced options", "Opções avançadas", "Shows the experimental and diagnostic rows in the tabs", "Mostra nas abas as linhas experimentais e de diagnóstico"}, new String[]{"version", "Version", "Versão", "", ""}, new String[]{"build", "Build", "Build", "", ""}, new String[]{"credits", "Credits", "Créditos", "Who made what", "Quem fez o quê"}, new String[]{"yt_belmante", "@belmante", "@belmante", "Credits: the port and the app. YouTube channel", "Créditos: o port e o app. Canal do YouTube"}, new String[]{"yt_bruno", "@BrunoSousaf", "@BrunoSousaf", "Credits: thanks for the help. YouTube channel", "Créditos: agradecimento pela ajuda. Canal do YouTube"}, new String[]{"channels", "Update channels online", "Atualizar canais online", "Sends only one anonymous GET request (no id, no device data) to refresh the channel logos and links; they are signed and checked in the app", "Envia apenas uma requisição GET anônima (sem id nem dados do aparelho) para atualizar logos e links dos canais; são assinados e conferidos no app"}, new String[]{"linkconfirm", "Confirm before opening links", "Confirmar antes de abrir links", "Shows the destination domain and asks before opening a channel", "Mostra o domínio de destino e pergunta antes de abrir um canal"}, new String[]{"licenses", "Licenses", "Licenças", "The software this app is built on", "Os programas em que este app se baseia"}, new String[]{"reset", "Restore defaults", "Restaurar padrões", "Puts every option of this tab back", "Volta todas as opções desta aba"}};

    private OptionsText() {
    }

    private static String[] find(String[][] strArr, String str) {
        for (String[] strArr2 : strArr) {
            if (strArr2[0].equals(str)) {
                return strArr2;
            }
        }
        return null;
    }

    static boolean hasTab(String str) {
        return find(TABS, str) != null;
    }

    static String tabName(String str) {
        String[] find = find(TABS, str);
        return find == null ? str : Lang.s(find[1], find[2]);
    }

    static String tabNote(String str) {
        String[] find = find(TABS, str);
        return find == null ? "" : Lang.s(find[3], find[4]);
    }

    static boolean hasRow(String str) {
        return find(ROWS, str) != null;
    }

    static String label(String str) {
        String[] find = find(ROWS, str);
        return find == null ? str : Lang.s(find[1], find[2]);
    }

    static String sub(String str) {
        String[] find = find(ROWS, str);
        return find == null ? "" : Lang.s(find[3], find[4]);
    }

    static String channelUrl(String str) {
        if ("yt_belmante".equals(str)) {
            return "https://www.youtube.com/@belmante";
        }
        if ("yt_bruno".equals(str)) {
            return "https://www.youtube.com/@BrunoSousaf";
        }
        return null;
    }

    static String actionCaption(String str) {
        str.hashCode();
        switch (str) {
            case "import":
                return Lang.s("Import", "Importar");
            case "gpu_info":
            case "logpath":
            case "licenses":
            case "credits":
            case "reportview":
                return Lang.s("View", "Ver");
            case "layout":
                return Lang.s("Edit", "Editar");
            case "mirror":
                return Lang.s("Mirror", "Espelhar");
            case "report":
                return Lang.s("Review", "Revisar");
            case "clearcache":
                return Lang.s("Clear", "Limpar");
            case "reportdel":
            case "wipe":
                return Lang.s("Delete", "Apagar");
            case "driver_download":
                return Lang.s("Download", "Baixar");
            case "resetlayout":
            case "reset":
                return Lang.s("Restore", "Restaurar");
            case "save_export":
                return Lang.s("Export", "Exportar");
            case "save_import":
                return Lang.s("Import", "Importar");
            case "diag":
                return Lang.s("Save", "Salvar");
            case "driver_test":
                return Lang.s("Test", "Testar");
            case "driver_import":
                return Lang.s("Import", "Importar");
            default:
                return Lang.s("Open", "Abrir");
        }
    }

    static String onOff(boolean z) {
        String str;
        String str2;
        if (z) {
            str = "On";
            str2 = "Ligado";
        } else {
            str = "Off";
            str2 = "Desligado";
        }
        return Lang.s(str, str2);
    }
}
