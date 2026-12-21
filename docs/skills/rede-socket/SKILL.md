---
name: nexusmod-rede-socket
description: >
  Usar quando um plugin NexusMod precisar de comunicação em REDE LOCAL com
  java.net.Socket/ServerSocket (sala de partida, anfitrião autoritativo,
  framing, heartbeat, reconexão), respeitando o ciclo de vida e a EDT do host.
  Para renderizar o jogo use a skill nexusmod-swing-jogo.
---

# Comunicação em rede local com java.net.Socket

Um plugin NexusMod roda dentro do mesmo JVM do host Swing. Toda I/O de rede
deve ocorrer **fora da EDT**, e todo estado de rede deve viver no **escopo do
plugin** (`services.scope().session()`), nunca em campos `static`.

> Referência: [plano-plugin-mermar](../../plano-plugin-mermar/README.md),
> fase 03 ([prompt-03](../../plano-plugin-mermar/prompt-03-sala-rede-socket.md)).

## Modelo recomendado

- **Anfitrião = servidor autoritativo:** abre `ServerSocket`; os clientes
  conectam com `Socket`. O servidor detém o estado canônico e valida cada
  ação; cada cliente recebe somente a visão autorizada (pública ou privada).
- **Framing:** mensagem UTF-8 com prefixo de tamanho (4 bytes big-endian) e
  envelope JSON próprio (use `com.dsg.nexusmod.json.*` do host, sem lib
  externa).
- **Threads:** uma thread leitora por conexão; gravação sincronizada por
  socket; chegada de mensagens aplicada na EDT via `SwingUtilities.invokeLater`.

## Passo 1 — Servidor

```java
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class ServidorPartida implements AutoCloseable {

	private final ServerSocket serverSocket;

	public ServidorPartida(int porta) throws IOException {
		this.serverSocket = new ServerSocket(porta);
	}

	public void iniciar() {
		Thread.ofVirtual().name("mermar-aceitador").start(() -> {
			while (!serverSocket.isClosed()) {
				try {
					Socket socket = serverSocket.accept();
					// registra conexão e lança uma thread leitora por cliente
				} catch (IOException e) {
					if (serverSocket.isClosed()) {
						return;
					}
					// loga e decide continuar
				}
			}
		});
	}

	@Override
	public void close() throws IOException {
		serverSocket.close();
	}
}
```

## Passo 2 — Cliente

```java
import java.io.IOException;
import java.net.Socket;

public class ClientePartida implements AutoCloseable {

	private final Socket socket;

	public ClientePartida(String host, int porta) throws IOException {
		this.socket = new Socket(host, porta);
	}

	@Override
	public void close() throws IOException {
		socket.close();
	}
}
```

## Passo 3 — Leitura completa (framing)

`InputStream.read` pode voltar parcial: use leitura exata para o cabeçalho e o
corpo.

```java
static byte[] lerExato(InputStream in, int tamanho) throws IOException {
	byte[] dados = new byte[tamanho];
	int lidos = 0;
	while (lidos < tamanho) {
		int n = in.read(dados, lidos, tamanho - lidos);
		if (n < 0) {
			throw new IOException("Fim de stream antes do tamanho esperado");
		}
		lidos += n;
	}
	return dados;
}
```

## Passo 4 — Ciclo de vida no plugin

- Inicie o servidor/cliente no `start()` da classe `Plugin` e feche tudo no
  `stop()` (desativação/remoção/atualização).
- Ao receber mensagem, publique para a UI/modelo via
  `SwingUtilities.invokeLater(...)`; nunca manipule Swing a partir da thread
  de leitura.
- Use **números de sequência** por conexão/jogador para idempotência: um
  comando repetido por reconexão não é aplicado duas vezes.

## Verificação

1. Teste de protocolo: framing, ordem e reconexão com aplicação única.
2. Dois processos/dispositivos: criar sala, entrar, prontidão, falha de
   conexão sem afirmar sucesso.
3. Derrubar a conexão em decisão pendente, reconectar e confirmar estado
   consistente e nenhuma duplicação.

## Armadilhas comuns

- Bloquear a EDT com `accept()`/`read()`: use threads (virtuais ou dedicadas).
- Estado de rede em `static`: impede o unload limpo do classloader.
- Não fechar sockets no `stop()`: conexões órfãs e portas ocupadas.
- Ler `read` como se fosse `readFully`: mensagens truncadas/corrompidas.
- Enviar o estado completo a todos: cada jogador deve receber apenas a visão
  autorizada.
