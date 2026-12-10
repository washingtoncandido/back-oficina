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
- Pré-cadastro de motocicletas vinculado ao cliente, com placa, marca, modelo e ano.
- Solicitações de PEÇA ou SERVIÇO vinculadas ao cliente, com vínculo da motocicleta obrigatório somente para SERVIÇO.

Última fase concluída: solicitação de PEÇA ou SERVIÇO. A API persistiu clientes, motocicletas e solicitações em SQLite, validou a propriedade da motocicleta e criou os endpoints protegidos por JWT.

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
        |       +--> Coleta moto somente se ela fizer parte da solicitação da PEÇA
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
| Placa da moto | Só para SERVIÇO; opcional para PEÇA | Identifica a motocicleta do atendimento quando ela existir. |
| Marca da moto | Só para SERVIÇO; opcional para PEÇA | Exemplo: Yamaha, Honda. |
| Modelo da moto | Só para SERVIÇO; opcional para PEÇA | Exemplo: Fazer 150, Bros 160. |
| Ano da moto | Só para SERVIÇO; opcional para PEÇA | Permite localizar peças compatíveis. |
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
- Pré-cadastro de motocicletas vinculadas ao cliente.
- Solicitações de PEÇA ou SERVIÇO vinculadas ao cliente, com moto obrigatória apenas para SERVIÇO.
- Consulta e movimentação de estoque nas três oficinas.
- Catálogo separado entre PEÇA e SERVIÇO.
- Perfis de vendedor, mecânico e proprietário.

Ainda não disponível neste fluxo:

- Registro da solicitação comercial como venda ou aprovação formal do serviço.
- Avaliação técnica e orçamento pelo mecânico.
- Aprovação, execução e faturamento da venda ou do serviço.

## Guia passo a passo das rotas

Este guia mostra cada rota separadamente e depois como usar várias rotas juntas.

### Convencoes simples

- `GET`: consulta dados; não altera o banco.
- `POST`: cria ou executa uma ação.
- `{id}`: substitua pelo número recebido em uma criação anterior.
- Rotas protegidas precisam do cabeçalho:

```powershell
$headers = @{ Authorization = "Bearer $($login.accessToken)" }
```

Perfis:

| Perfil | Pode usar |
|---|---|
| `SELLER` | clientes, motos, solicitações, estoque e movimentações |
| `MECHANIC` | clientes, motos, solicitações, estoque e movimentações |
| `OWNER` | todas as áreas, incluindo catálogo, métricas e backups |

Erros seguem o formato `{"code":"...","message":"..."}`. Exemplos comuns: `400` parâmetro inválido, `401` sem login, `403` perfil sem acesso, `404` registro inexistente e `422` regra de negócio inválida.

### 1. Verificar se a API está funcionando

**Rota:** `GET /health`  
**Acesso:** livre, sem token.

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/health"
```

Resultado esperado: `status` igual a `UP`.

### 2. Fazer login

**Rota:** `POST /auth/login`  
**Acesso:** livre.

```powershell
$body = @{ username = "owner"; password = "change-me" } | ConvertTo-Json
$login = Invoke-RestMethod -Uri "http://localhost:8080/auth/login" -Method Post -ContentType "application/json" -Body $body
$headers = @{ Authorization = "Bearer $($login.accessToken)" }
```

Guarde `$login.accessToken`. Ele será usado nas rotas protegidas.

### 3. Consultar oficinas

**Rotas:**

- `GET /workshops`: lista todas.
- `GET /workshops/{workshopId}`: consulta uma oficina.

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/workshops" -Headers $headers
Invoke-RestMethod -Uri "http://localhost:8080/workshops/1" -Headers $headers
```

Use o `workshopId` para consultar estoque ou registrar movimentações.

### 4. Consultar o catálogo

**Rotas:**

- `GET /catalog-items`
- `GET /catalog-items/{catalogItemId}`
- `POST /catalog-items`: proprietário

Filtros combináveis: `query`, `brand`, `minPrice` e `maxPrice`.

```powershell
Invoke-RestMethod "http://localhost:8080/catalog-items?query=rolamento&brand=TKN" -Headers $headers
Invoke-RestMethod "http://localhost:8080/catalog-items/2" -Headers $headers
```

Criar uma PEÇA:

```powershell
$piece = @{
  description = "ROLAMENTO 6305 ZZ C3 TKN"
  itemType = "PECA"
  price = 42.50
  initialWorkshopId = 1
  initialStockQuantity = 20
} | ConvertTo-Json

Invoke-RestMethod -Uri "http://localhost:8080/catalog-items" -Method Post -Headers $headers -ContentType "application/json" -Body $piece
```

A descrição de PEÇA deve estar em CAIXA ALTA e no formato `TIPO + MODELOS + MARCA/ESPECIFICACAO`.

Criar um SERVIÇO:

```powershell
$service = @{ description = "TROCA DE ÓLEO E FILTRO"; itemType = "SERVICO"; price = 75.00 } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/catalog-items" -Method Post -Headers $headers -ContentType "application/json" -Body $service
```

Um SERVIÇO não pode receber estoque inicial.

### 5. Cadastrar e consultar clientes

**Rotas:**

- `POST /customers`
- `GET /customers`
- `GET /customers?query={texto}`
- `GET /customers/{customerId}`

Campos: `name` obrigatório, `contact1` obrigatório, `email` opcional e `contact2` opcional.

```powershell
$customerBody = @{ name = "João Silva"; email = "joao@example.com"; contact1 = "62999990001"; contact2 = "62988880002" } | ConvertTo-Json
$customer = Invoke-RestMethod -Uri "http://localhost:8080/customers" -Method Post -Headers $headers -ContentType "application/json" -Body $customerBody

Invoke-RestMethod "http://localhost:8080/customers?query=Joao" -Headers $headers
Invoke-RestMethod "http://localhost:8080/customers/$($customer.id)" -Headers $headers
```

### 6. Cadastrar e consultar motocicletas

**Rotas:**

- `POST /customers/{customerId}/motorcycles`
- `GET /customers/{customerId}/motorcycles`
- `GET /motorcycles/{motorcycleId}`

Campos: `plate`, `brand`, `model` e `year`.

```powershell
$motorcycleBody = @{ plate = "abc1d23"; brand = "Yamaha"; model = "Fazer 150"; year = 2024 } | ConvertTo-Json
$motorcycle = Invoke-RestMethod -Uri "http://localhost:8080/customers/$($customer.id)/motorcycles" -Method Post -Headers $headers -ContentType "application/json" -Body $motorcycleBody

Invoke-RestMethod "http://localhost:8080/customers/$($customer.id)/motorcycles" -Headers $headers
Invoke-RestMethod "http://localhost:8080/motorcycles/$($motorcycle.id)" -Headers $headers
```

A placa é normalizada em maiúsculas e sem caracteres especiais.

### 7. Consultar estoque

**Rotas:**

- `GET /stock/{catalogItemId}?currentWorkshopId={workshopId}`
- `GET /stock/workshops/{workshopId}/items/{catalogItemId}`

```powershell
Invoke-RestMethod "http://localhost:8080/stock/2?currentWorkshopId=1" -Headers $headers
Invoke-RestMethod "http://localhost:8080/stock/workshops/1/items/2" -Headers $headers
```

A primeira mostra os saldos nas três oficinas e destaca a oficina informada. A segunda mostra apenas o saldo de uma oficina.

### 8. Registrar movimentação de estoque

**Rotas:**

- `POST /stock-movements`
- `GET /stock-movements`
- `GET /stock-movements?workshopId={workshopId}`
- `GET /stock-movements?catalogItemId={catalogItemId}`

`IN`, `OUT` e `ADJUSTMENT` usam quantidade inteira:

- `IN`: entrada positiva, por exemplo `10`.
- `OUT`: saída positiva, por exemplo `2`.
- `ADJUSTMENT`: positivo para aumentar ou negativo para diminuir.

```powershell
$movement = @{ workshopId = 1; catalogItemId = 2; movementType = "OUT"; quantity = 2 } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/stock-movements" -Method Post -Headers $headers -ContentType "application/json" -Body $movement

Invoke-RestMethod "http://localhost:8080/stock-movements?workshopId=1" -Headers $headers
```

Não é permitido movimentar um SERVIÇO ou deixar saldo negativo. O resultado inclui saldo anterior, saldo novo e usuário responsável.

### 9. Criar e consultar solicitações

**Rotas:**

- `POST /service-requests`
- `GET /service-requests/{serviceRequestId}`
- `GET /customers/{customerId}/service-requests`

Payload básico:

```text
{
  "customerId": 1,
  "catalogItemId": 2,
  "motorcycleId": null
}
```

Solicitação de PEÇA sem moto:

```powershell
$partRequest = @{ customerId = $customer.id; catalogItemId = 2; motorcycleId = $null } | ConvertTo-Json
$partRequestResult = Invoke-RestMethod -Uri "http://localhost:8080/service-requests" -Method Post -Headers $headers -ContentType "application/json" -Body $partRequest

Invoke-RestMethod "http://localhost:8080/service-requests/$($partRequestResult.id)" -Headers $headers
```

Solicitação de SERVIÇO com moto:

```powershell
$serviceRequest = @{ customerId = $customer.id; catalogItemId = 4; motorcycleId = $motorcycle.id } | ConvertTo-Json
$serviceRequestResult = Invoke-RestMethod -Uri "http://localhost:8080/service-requests" -Method Post -Headers $headers -ContentType "application/json" -Body $serviceRequest

Invoke-RestMethod "http://localhost:8080/customers/$($customer.id)/service-requests" -Headers $headers
```

Regras:

- PEÇA: `motorcycleId` pode ser `null`.
- SERVIÇO: `motorcycleId` é obrigatório.
- A moto deve pertencer ao mesmo `customerId`.
- Moto de outro cliente gera erro `422`.
- Solicitação não realiza baixa automática de estoque.

### 10. Consultar métricas

**Rotas:**

- `GET /admin/metrics`: JSON, somente proprietário e exige JWT.
- `GET /metrics`: texto Prometheus, pode usar `METRICS_TOKEN`.

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/admin/metrics" -Headers $headers
Invoke-RestMethod -Uri "http://localhost:8080/metrics"
```

Com `METRICS_TOKEN` configurado:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/metrics" -Headers @{ Authorization = "Bearer $env:METRICS_TOKEN" }
```

### 11. Criar, listar e restaurar backups

Todas as rotas exigem usuário `OWNER`.

Criar:

```powershell
$backup = Invoke-RestMethod -Uri "http://localhost:8080/admin/backups" -Method Post -Headers $headers
```

Listar:

```powershell
$backups = Invoke-RestMethod -Uri "http://localhost:8080/admin/backups" -Headers $headers
```

Restaurar pelo nome mostrado na listagem:

```powershell
$backupName = $backups.backups[0].name
Invoke-RestMethod -Uri "http://localhost:8080/admin/backups/$backupName/restore" -Method Post -Headers $headers
```

A restauração substitui o banco atual pelo conteúdo do backup escolhido.

## Fluxo completo de uso no balcão

### Fluxo A: venda ou solicitação de peça

1. Faça login com perfil `SELLER`, `MECHANIC` ou `OWNER`.
2. Procure o cliente com `GET /customers?query={texto}`.
3. Se não existir, crie-o com `POST /customers`.
4. Opcional: cadastre ou consulte uma moto usando `/motorcycles`.
5. Consulte o catálogo com `GET /catalog-items`.
6. Consulte o estoque da peça nas três oficinas.
7. Opcionalmente registre movimentação com `POST /stock-movements`.
8. Crie a solicitação de PEÇA com `POST /service-requests` e `motorcycleId` igual a `null` ou ao ID da moto.
9. Consulte o resultado com `GET /service-requests/{id}` ou liste as solicitações do cliente.

### Fluxo B: solicitação de serviço

1. Faça login com perfil `SELLER`, `MECHANIC` ou `OWNER`.
2. Identifique ou cadastre o cliente.
3. Consulte as motos existentes do cliente.
4. Cadastre uma moto caso ela ainda não exista.
5. Consulte o catálogo e escolha um item do tipo `SERVICO`.
6. Crie a solicitação com `motorcycleId` igual ao ID da moto do cliente.
7. Consulte a solicitação criada ou todas as solicitações do cliente.

### Fluxo C: operação conjunta entre usuários

1. O vendedor cria/identifica o cliente e a moto.
2. O vendedor consulta catálogo e estoque.
3. O mecânico pode consultar a solicitação e o vínculo da moto.
4. O proprietário pode acompanhar métricas e criar/restaurar backups.
5. A movimentação de estoque registra o nome do usuário autenticado que realizou a operação.

## Resumo rápido das rotas

| Funcionalidade | Método | Rota | Acesso |
|---|---|---|---|
| Saúde | `GET` | `/health` | Público |
| Login | `POST` | `/auth/login` | Público |
| Oficinas | `GET` | `/workshops`, `/workshops/{id}` | JWT |
| Catálogo | `GET/POST` | `/catalog-items`, `/catalog-items/{id}` | JWT; criação por OWNER |
| Clientes | `GET/POST` | `/customers`, `/customers/{id}` | SELLER, MECHANIC, OWNER |
| Motocicletas | `GET/POST` | `/customers/{id}/motorcycles`, `/motorcycles/{id}` | SELLER, MECHANIC, OWNER |
| Estoque | `GET` | `/stock/...` | JWT |
| Movimentações | `GET/POST` | `/stock-movements` | SELLER, MECHANIC, OWNER |
| Solicitações | `GET/POST` | `/service-requests`, `/customers/{id}/service-requests` | SELLER, MECHANIC, OWNER |
| Métricas JSON | `GET` | `/admin/metrics` | OWNER |
| Métricas Prometheus | `GET` | `/metrics` | Token opcional |
| Backups | `GET/POST` | `/admin/backups`, `/admin/backups/{name}/restore` | OWNER |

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
- Cadastro de motocicletas vinculadas ao cliente.
- Solicitações de PEÇA ou SERVIÇO com validação da motocicleta.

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

Solicitação de PEÇA ou SERVIÇO concluída. Próximas etapas funcionais recomendadas:

- Registro da solicitação como venda ou aprovação formal do serviço.
- Rotação e persistência dos logs estruturados.
- Alertas para erros 5xx e inconsistências de estoque.
- Histórico administrativo avançado por oficina e perfil.
- Testes HTTP autenticados com tokens reais.

## Estrutura ainda fora do escopo

Ainda não foram implementados:

- Descontos e código de autorização do dono.
- Revisão técnica da moto.
- Geração e envio manual de documentos.
- Faturamento consolidado por oficina.
