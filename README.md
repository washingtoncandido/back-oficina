# Oficinas API

API backend em Kotlin + Gradle para o sistema das 3 oficinas de moto. O projeto concentra consultas de estoque, movimentações, autenticação por perfis e administração de backups em uma API HTTP construída com Ktor.

## Estado atual

O projeto está na branch `develop`, com as seguintes fases implementadas:

- API inicial de estoque.
- Testes unitários do domínio e da API.
- Persistência SQLite.
- Estoque independente nas três oficinas.
- Entrada, saída e ajuste de estoque.
- Bloqueio de movimentação para `SERVICO`.
- Proteção contra saldo negativo.
- Movimentações concorrentes protegidas por transação `BEGIN IMMEDIATE`.
- CORS para aplicações locais.
- Autenticação JWT com perfis `SELLER`, `MECHANIC` e `OWNER`.
- Senhas armazenadas com BCrypt.
- Backup, listagem e restauração do banco SQLite.
- Validação de integridade dos backups.
- Auditoria do usuário responsável em cada movimentação de estoque.
- Logs estruturados das requisições HTTP.
- Métricas básicas de requisições, respostas e movimentações.
- Exportação compatível com Prometheus em `/metrics`.
- Cadastro rápido de clientes com nome, email opcional e dois contatos telefônicos.
- Centralização das conexões SQLite em `DatabaseProvider` e `SqliteDatabaseProvider`.
- Configuração compartilhada de `busy_timeout` e `foreign_keys` em todas as conexões SQLite.
- Composição única do banco: usuários, estoque, clientes e backups recebem o mesmo `DatabaseProvider`.
- Inicialização e migração centralizadas em `SqliteSchemaInitializer`.
- Migrações registradas em `schema_migrations` e reexecutáveis sem duplicar alterações.

Última fase concluída: Fase 4 da melhoria arquitetural — inicialização SQLite centralizada. O `Main.kt` cria o esquema pelo `SqliteSchemaInitializer` antes de construir os repositórios. Tabelas, índices, migrações e dados iniciais deixaram de ser responsabilidade dos repositórios individuais. O provedor continua centralizando conexões, PRAGMAs e o caminho ativo do banco.

## Arquitetura

O projeto segue arquitetura em camadas:

```text
src/
  model/       Entidades, enums e DTOs de entrada e saída
  repository/  Contratos e implementações de acesso a dados
  service/     Regras de negócio e autenticação
  routes/      Rotas REST e tratamento HTTP
  test/        Testes unitários, integração SQLite e endpoints HTTP
```

Na melhoria arquitetural, as implementações SQLite recebem um `DatabaseProvider`. Ele centraliza o caminho do banco, a abertura de conexões e os PRAGMAs `busy_timeout` e `foreign_keys`. O `SqliteSchemaInitializer` centraliza tabelas, índices, migrações por versão e seeds iniciais. Estoque, usuários, clientes e backups compartilham a mesma infraestrutura sem chamarem `DriverManager` diretamente ou configurarem caminhos independentes.

Dependências principais:

- Kotlin 1.9.24
- Gradle
- Ktor 2.3.13
- SQLite JDBC
- JUnit 5
- Auth0 JWT
- BCrypt

## Requisitos

- Java/JDK 21
- Windows PowerShell
- Gradle Wrapper incluído no projeto

## Configuração

As variáveis podem ser definidas no terminal PowerShell:

```powershell
$env:PORT = "8080"
$env:DATABASE_PATH = "oficinas.db"
$env:BACKUP_DIRECTORY = "backups"
$env:JWT_SECRET = "troque-este-segredo"
$env:ADMIN_USERNAME = "owner"
$env:ADMIN_PASSWORD = "change-me"
$env:CORS_ALLOWED_HOSTS = "localhost,127.0.0.1"
$env:METRICS_TOKEN = "troque-tambem-este-token"
```

Variáveis:

| Variável | Padrão | Uso |
|---|---|---|
| `PORT` | `8080` | Porta HTTP |
| `DATABASE_PATH` | `oficinas.db` | Arquivo SQLite |
| `BACKUP_DIRECTORY` | `backups` | Diretório dos backups |
| `JWT_SECRET` | segredo de desenvolvimento | Assinatura dos tokens JWT |
| `ADMIN_USERNAME` | `owner` | Usuário proprietário criado na inicialização |
| `ADMIN_PASSWORD` | `change-me` | Senha do proprietário |
| `CORS_ALLOWED_HOSTS` | localhost e 127.0.0.1 | Origem permitida pelo CORS |
| `METRICS_TOKEN` | vazio | Proteção opcional do endpoint `/metrics` por Bearer token |

Em ambiente real, altere obrigatoriamente `JWT_SECRET` e `ADMIN_PASSWORD`.

## Executando

Inicie a API:

```powershell
./gradlew.bat run
```

A API ficará disponível em:

```text
http://localhost:8080
```

Verifique o estado:

```powershell
Invoke-RestMethod http://localhost:8080/health
```

## Autenticação

Faça login:

```powershell
$body = @{ username = "owner"; password = "change-me" } | ConvertTo-Json

$login = Invoke-RestMethod `
  -Uri "http://localhost:8080/auth/login" `
  -Method Post `
  -ContentType "application/json" `
  -Body $body

$headers = @{ Authorization = "Bearer $($login.accessToken)" }
```

Perfis disponíveis:

- `SELLER`: vendedor.
- `MECHANIC`: mecânico.
- `OWNER`: proprietário com acesso administrativo.

Sem token, as rotas protegidas retornam `401`. Perfis sem permissão retornam `403`.

## Fluxo de atendimento da loja

O fluxo abaixo representa a operação planejada do balcão até a conclusão do atendimento:

```text
Cliente chega à oficina
        |
        v
Vendedor identifica o pedido
        |
        +--> Compra de PEÇA
        |       |
        |       +--> Identifica ou cadastra o cliente
        |       +--> Coleta moto: placa, marca, modelo e ano
        |       +--> Coleta preferência: peça ORIGINAL ou SIMILAR
        |       +--> Pesquisa o catálogo e o estoque das 3 oficinas
        |       +--> Confirma disponibilidade na oficina atual
        |       +--> Monta a venda e confirma pagamento
        |       +--> Dá baixa no estoque no momento definido pela venda
        |
        +--> Solicitação de SERVIÇO
                |
                +--> Identifica ou cadastra o cliente
                +--> Coleta moto: placa, marca, modelo e ano
                +--> Coleta o problema, solicitação e observações
                +--> Mecânico avalia a moto e monta o orçamento
                +--> Cliente aprova o serviço
                +--> Serviço é executado e registrado
                +--> Peças usadas são baixadas conforme o fluxo comercial
                +--> Nota/faturamento é gerado depois, conforme a fase futura
```

### Dados coletados no atendimento

| Informação | Obrigatória | Observação |
|---|---:|---|
| Nome do cliente | Sim | Identifica o cadastro do cliente. |
| E-mail | Não | Deve ser válido quando informado. |
| Contato 1 | Sim | Número principal de celular ou telefone. |
| Contato 2 | Não | Número secundário de celular ou telefone. |
| Placa da moto | Sim, para PEÇA ou SERVIÇO | Identifica a motocicleta do atendimento. |
| Marca da moto | Sim, para PEÇA ou SERVIÇO | Exemplo: Yamaha, Honda. |
| Modelo da moto | Sim, para PEÇA ou SERVIÇO | Exemplo: Fazer 150, Bros 160. |
| Ano da moto | Sim, para PEÇA ou SERVIÇO | Permite localizar peças compatíveis. |
| Tipo da demanda | Sim | PEÇA ou SERVIÇO. |
| Preferência de peça | Conforme o pedido | ORIGINAL ou SIMILAR. |

### Separação entre peça e serviço

- **PEÇA:** possui preço próprio, descrição em CAIXA ALTA no padrão `TIPO + MODELO(S) + MARCA/ESPECIFICAÇÃO` e movimenta estoque.
- **SERVIÇO:** possui preço fixo, não movimenta estoque diretamente e pode exigir peças adicionais durante a execução.
- Cada oficina mantém seu próprio estoque das três unidades. Consultas consolidadas podem comparar saldos, sempre destacando a oficina atual.
- O momento exato da baixa de estoque, a transferência entre oficinas e o formato final da nota ainda não estão definidos.

### Estado atual versus próximas etapas

Já disponível:

- Cadastro rápido de clientes.
- Consulta e movimentação de estoque nas três oficinas.
- Catálogo separado entre PEÇA e SERVIÇO.
- Perfis de vendedor, mecânico e proprietário.

Ainda não disponível neste fluxo:

- Cadastro de motocicleta vinculado ao cliente.
- Registro da demanda comercial como venda ou solicitação de serviço.
- Avaliação técnica e orçamento pelo mecânico.
- Aprovação, execução e faturamento da venda ou do serviço.
- Geração da nota fiscal/documento comercial.

## Principais endpoints

### Saúde

- `GET /health`

### Autenticação

- `POST /auth/login`

### Oficinas

- `GET /workshops`
- `GET /workshops/{workshopId}`

### Catálogo

- `GET /catalog-items`
- `GET /catalog-items/{catalogItemId}`
- `POST /catalog-items` — proprietário

Filtros disponíveis:

- `query`
- `brand`
- `minPrice`
- `maxPrice`

### Clientes

- `GET /customers`
- `GET /customers?query={nome, email ou contato}`
- `GET /customers/{customerId}`
- `POST /customers`

Campos de criação:

- `name`: nome do cliente, obrigatório.
- `email`: email do cliente, opcional e validado quando informado.
- `contact1`: telefone ou celular principal, obrigatório.
- `contact2`: telefone ou celular secundário, opcional.

As rotas de clientes exigem JWT e permitem perfis `SELLER`, `MECHANIC` e `OWNER`.

Exemplo:

```powershell
$customer = @{ name = "João Silva"; email = "joao.silva@example.com"; contact1 = "62999990001"; contact2 = "62988880002" } | ConvertTo-Json

Invoke-RestMethod `
  -Uri "http://localhost:8080/customers" `
  -Method Post `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $customer
```

### Estoque

- `GET /stock/{catalogItemId}?currentWorkshopId={workshopId}`
- `GET /stock/workshops/{workshopId}/items/{catalogItemId}`

### Movimentações

- `GET /stock-movements`
- `GET /stock-movements?workshopId={workshopId}`
- `GET /stock-movements?catalogItemId={catalogItemId}`
- `POST /stock-movements` — vendedor, mecânico ou proprietário

Tipos de movimentação:

- `IN`: entrada.
- `OUT`: saída.
- `ADJUSTMENT`: ajuste positivo ou negativo.

Cada movimentação registrada inclui `actorUsername`, identificando o usuário autenticado responsável pela operação. Movimentações feitas por processos internos podem registrar o valor como nulo.

### Métricas administrativas

- `GET /admin/metrics` — proprietário
- `GET /metrics` — scraping Prometheus; protegido por `METRICS_TOKEN` quando configurado

A resposta inclui uptime, total de requisições, respostas de sucesso, erros 4xx, erros 5xx e movimentações por tipo (`IN`, `OUT`, `ADJUSTMENT`).

### Backups

- `GET /admin/backups` — proprietário
- `POST /admin/backups` — proprietário
- `POST /admin/backups/{backupName}/restore` — proprietário

Exemplo protegido:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/workshops" `
  -Headers $headers
```

Crie um backup:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/admin/backups" `
  -Method Post `
  -Headers $headers
```

Liste os backups:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/admin/backups" `
  -Headers $headers
```

## Testes

Execute toda a suíte:

```powershell
./gradlew.bat test
```

A suíte cobre:

- Estoque e validações de domínio.
- Persistência SQLite.
- Reinicialização da API.
- Concorrência de movimentações.
- Endpoints HTTP e erros.
- CORS.
- Login JWT e perfis.
- Backup, restauração e integridade.
- Auditoria do usuário responsável nas movimentações.
- Métricas operacionais e logs HTTP estruturados.
- Contadores de requisições, respostas e movimentações.
- Cadastro rápido de clientes.

## Regras do domínio

- Existem três oficinas com estoque independente.
- `PECA` usa descrição em CAIXA ALTA no padrão `TIPO + MODELO(S) + MARCA/ESPECIFICAÇÃO`.
- `SERVICO` possui preço fixo e não movimenta estoque.
- Movimentação registra saldo anterior, saldo resultante e data/hora ISO-8601.
- Saída ou ajuste negativo não pode deixar saldo negativo.
- Valores monetários usam `BigDecimal`.

## Histórico das fases

- `905a99c` — início do projeto.
- `aa3e2e0` — API inicial de estoque.
- `d3b53a7` — testes da primeira fase.
- `5d71ef2` — persistência SQLite.
- `113adaa` — integração HTTP e CORS.
- `3dba7e8` — concorrência de movimentações.
- `b783e6b` — autenticação JWT e perfis.
- `ddab957` — backup e restauração administrativa.
- `10e8a81` — auditoria do usuário responsável nas movimentações.
- `bb72ce7` — observabilidade operacional com métricas e logs.
- `adf6ecb` — exportação Prometheus em `/metrics`.
- `213bc38` — cadastro rápido de clientes.
- `e1d76ce` — ajuste dos dados do cliente com email.

## Próxima melhoria recomendada

Próxima melhoria arquitetural concluída. Próxima etapa funcional recomendada:

- Pré-cadastro da moto vinculada ao cliente.
- Solicitação de PEÇA ou SERVIÇO no atendimento.
- Rotação e persistência dos logs estruturados.
- Alertas para erros 5xx e inconsistências de estoque.
- Histórico administrativo avançado por oficina e perfil.
- Testes HTTP autenticados com tokens reais.

## Estrutura ainda fora do escopo

Ainda não foram implementados:

- Cadastro de motocicleta vinculado ao cliente.
- Descontos e código de autorização do dono.
- Revisão técnica da moto.
- Geração e envio manual de documentos.
- Faturamento consolidado por oficina.
