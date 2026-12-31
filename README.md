# OBS Reference Data Service

Спільні довідники та офіційні курси валют для сервісів OBS. Java 25, Spring Boot 4.0.11, Spring Data JPA, PostgreSQL 18, Flyway, Spring gRPC.

## Довідники

| Джерело | Коди | Оновлення |
| --- | --- | --- |
| НБУ через [obs-nbu-adapter](../obs-nbu-adapter/README.md) | Усі довідники, які публікує НБУ (311 на 25.12.2026), `banks`, `bank_branches` | Кожні 30 хвилин перевіряється перелік; завантажується лише змінене, повна звірка раз на 24 години, банків — раз на 6 |
| Разом із сервісом | `iban_countries` — довжина й формат IBAN; `tax_payment_codes` — коди видів сплати, наказ Мінфіну № 148 | З новою версією сервісу |
| Веде банк | `bic`, `non_working_days`, `budget_classification` | `ReplaceDirectory` через бекофіс |

Найуживаніші довідники НБУ: `kl_r040` — коди операцій (стаття платіжного балансу), `kl_r030` — валюти, `kl_k040` — країни, `kl_k110` — види економічної діяльності, `kl_r020` — балансові рахунки, `kod_f027` — індикатори валютного нагляду, `kod_f090` — мета переказу, `kod_f092` — підстава купівлі чи продажу валюти, `kod_f108` — призначення платежу.

До `banks` додаються НБУ (`300001`) і Казначейство (`820172`, `899998`): у реєстрі банків їх немає, а в розрахунках вони беруть участь. Світовий довідник BIC ліцензує SWIFT, відкритого джерела немає, тому `bic` завантажує банк.

Правила:

- Версія довідника змінюється лише разом зі змістом.
- Код, що зник із джерела, не видаляється, а стає `active=false`: на нього посилаються старі документи.
- Якщо завантаження порожнє або менше за половину попереднього, воно відхиляється (`SUSPICIOUS_SHRINK`), діє остання добра версія, а помилку видно в `last_error`.
- `LookupEntries` розрізняє `NOT_FOUND` (коду немає) та `UNAVAILABLE` (довідник не завантажено, висновків робити не можна).

## Курси

Курси зберігаються на кожен день. Під час першого запуску завантажуються останні 30 днів (`REFERENCE_RATE_HISTORY_DAYS`). Сьогоднішній і наступні дні запитуються щоразу, тож виправлення НБУ замінюють попередні значення. `GetOfficialRates` повертає курс на вказаний день або найближчий попередній, не старіший за 10 днів, разом із його датою. UAH завжди 1.

## API

[Контракт](api/src/main/proto/obs/reference/v1/reference_data.proto), лише mTLS:

| Сервіс | Allowlist | RPC |
| --- | --- | --- |
| `ReferenceDataService` | `REFERENCE_READERS` | `ListDirectories`, `ListEntries` (пошук, сторінки), `LookupEntries` (до 100 кодів за раз), `GetOfficialRates` |
| `ReferenceDataAdminService` | `REFERENCE_ADMINISTRATORS` | `ReplaceDirectory`: повна заміна з `expected_version`; подія `REFERENCE_DIRECTORY_REPLACED` потрапляє в центральний аудит |

HTTP віддає лише health. Публічного REST API для клієнтів ще немає.

## Запуск

- `REFERENCE_DB_URL`, `REFERENCE_DB_USERNAME`, `REFERENCE_DB_PASSWORD`;
- `REFERENCE_TLS_CERTIFICATE`, `REFERENCE_TLS_PRIVATE_KEY`, `REFERENCE_TLS_CA`;
- `REFERENCE_NBU_ADDRESS`, `REFERENCE_NBU_TLS_CERTIFICATE`, `REFERENCE_NBU_TLS_PRIVATE_KEY`, `REFERENCE_NBU_TLS_CA` — разом. Без них сервіс віддає вже збережене й нічого не оновлює;
- `REFERENCE_KAFKA_BOOTSTRAP_SERVERS` для аудиту.

Порти: gRPC `9102`, health `8102`.

```bash
./scripts/verify.sh
```

Тести використовують справжні PostgreSQL і mTLS, адаптер НБУ в них замінено.
