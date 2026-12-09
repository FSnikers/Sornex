# Развёртывание Sornex

`provision-ct.sh` запускается один раз внутри отдельного Debian 12 CT. Сайт и API слушают `10.10.10.215:5080`; Nginx Proxy Manager публикует `https://sornex.we4.online` и выпускает TLS-сертификат. Повторные публикации копируют результат `dotnet publish` в `/opt/sornex/current` и перезапускают `sornex.service`. База `/var/lib/sornex/sornex.sqlite` в публикацию не входит.

Для публикации на Windows:

```powershell
dotnet publish .\Sornex.Server\Sornex.Server.csproj -c Release --no-restore -o .\publish
tar -czf .\sornex-publish.tar.gz -C .\publish .
```

Архив передаётся на Proxmox-хост, затем `pct push 215 /tmp/sornex-publish.tar.gz /tmp/sornex-publish.tar.gz`; внутри CT: `tar -xzf /tmp/sornex-publish.tar.gz -C /opt/sornex/current`, `systemctl restart sornex`, `curl -fsS http://127.0.0.1:5080/api/healthz`.

Все реквизиты задаются только в `/etc/sornex/server.env` (права `0640`, владелец `root:sornex`). Для Google Play нужны `SORNEX_PLAY_PRODUCT_ID` и путь к JSON сервисного аккаунта в `SORNEX_GOOGLE_SERVICE_ACCOUNT_PATH`; для ЮKassa — `SORNEX_YOO_SHOP_ID`, `SORNEX_YOO_SECRET_KEY`, `SORNEX_YOO_AMOUNT_KOPECKS`, `SORNEX_YOO_VAT_CODE`. Эти значения должны соответствовать реальным товарам, налоговому режиму и договору. После изменения файла перезапустите службу. Когда платёж включён, зарегистрируйте у ЮKassa webhook `payment.succeeded`, `payment.canceled`, `refund.succeeded` на `/api/v1/yoo/webhook`.

Резервное копирование: сохраняйте `/var/lib/sornex` и `/etc/sornex` в отдельный защищённый бэкап. Обычный бэкап CT также должен включать эти каталоги. Проверка: `/api/healthz` должен возвращать `status=ok`; `/api/v1/config` показывает, какие методы оплаты действительно активны.
