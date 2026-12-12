# LAN Link Companion - Servidor Windows

Suite de companheiro PC-para-Android sobre rede local (LAN/Wi-Fi), inspirada no AMD Link. Funciona 100% localmente, sem servidores em nuvem.

## Portas fixas do protocolo

| Servico | Porta |
|---------|-------|
| Descoberta UDP (beacon) | 50505 |
| HTTP + WebSocket | 50506 |
| Autenticacao | query param / header `token` (PIN de 6 digitos) |

## Instalacao

```powershell
cd windows-server
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

## Execucao

```powershell
python main.py
```

Ao iniciar, o servidor exibe no console e na bandeja do sistema:
- Endereco IPv4 local
- Porta HTTP/WebSocket (50506)
- PIN de autenticacao (gerado aleatoriamente a cada inicializacao)

O app Android deve enviar um datagrama UDP para a porta 50505 (discover) para localizar o servidor automaticamente, depois conectar o WebSocket em `ws://<ip>:50506/ws?token=<PIN>`.

## Pastas

- `shared/` - arquivos compartilhados com o Android (listagem, download e upload via HTTP)
- `capturas/` - capturas de tela salvas pelo servidor
- `assets/` - icone da bandeja do sistema (gerado automaticamente se ausente)

## Endpoints HTTP

- `GET /` - informacoes do servidor (ip, porta, token, URL do WebSocket)
- `GET /files` - listagem da pasta compartilhada
- `GET /files/{caminho}` - download de arquivo
- `POST /files/{caminho}` - upload de arquivo
- `GET /captures` - listagem de capturas de tela
- `GET /captures/{nome}` - download de captura
- `WebSocket /ws?token=<PIN>` - controle, telemetria e stream de tela
