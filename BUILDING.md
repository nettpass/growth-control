# Сборка модов

Этот проект собирается автоматически через GitHub Actions.

## Как скачать готовый мод

1. Откройте вкладку **Actions** в репозитории.
2. Выберите последний успешный запуск workflow **Build**.
3. Скачайте артефакт **growth-control-jar** — внутри готовый `.jar`.

Либо возьмите файл из раздела **Releases**, если доступен последний релиз.

## Как собрать самому

Требуется **JDK 21** (например, Eclipse Temurin) и подключение к интернету.

```bash
git clone https://github.com/nettpass/growth-control.git
cd growth-control
./gradlew build          # Linux / macOS
gradlew.bat build        # Windows
```

Готовый файл появится в `build/libs/growthcontrol-1.0.0.jar`.

Первый запуск скачивает и подготавливает Minecraft — это занимает несколько минут
и требует около 1 ГБ свободного места. Повторные сборки проходят быстро.

## Запуск для отладки

```bash
./gradlew runClient      # клиент с модом
./gradlew runServer      # сервер с модом
```
