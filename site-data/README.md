# Site data

`assets.json` — файл реестра активов для сайта Asset Desk (GitHub Pages, каталог `docs/`).

Формат:

```json
{
  "version": 1,
  "updatedAt": "2026-12-24T00:00:00.000Z",
  "items": [
    {
      "id": "uuid",
      "category": "verification | phone | gift",
      "title": "Название",
      "identifier": "Аккаунт / владелец / получатель",
      "status": "pending | verified | rejected | archived | ...",
      "amount": 1500,
      "details": "Заметки",
      "tags": ["тег"],
      "createdAt": "ISO-дата",
      "updatedAt": "ISO-дата"
    }
  ]
}
```

> Внимание: репозиторий публичный, поэтому содержимое `assets.json` доступно всем.
> Не храните здесь пароли, коды подтверждения и другую чувствительную информацию.
> Сайт по умолчанию хранит данные только в localStorage браузера.
