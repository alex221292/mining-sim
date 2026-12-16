# M7.8 — Сохранение игрока и интеграция

Статус: реализовано; ручная GUI-приёмка пользователем ожидается. MSIM v9 расширяет данные fixed-block v8 и сохраняет читатели v1–v8. Старые файлы не содержат игрока и загружаются в SANDBOX. После любой успешной загрузки мир на паузе; в PLAYER камера находит игрока и выбирается Mining. Ctrl+S сохраняет, Ctrl+O загружает. Подтверждение замены сессии с непустым инвентарём сохраняется.

## Формат и владение

Все поля big-endian; CRC32 по-прежнему покрывает данные. После геологического профиля v8 записаны байт режима (0 SANDBOX, 1 PLAYER), байт наличия игрока (0/1), а при наличии: double x/y центра ступней в клетках; байты направления (LEFT/RIGHT), позы (STANDING/CROUCHING); double скорости x/y в клетках в секунду; байты lifecycle (ACTIVE/BURIED) и движения (NORMAL/SWIMMING); затем инвентарь игрока. Значения enum следуют указанному порядку с нуля. Инвентарь содержит байт типа capacity, int64 массу и объём, int32 число слотов; сыпучие составы и точные фракции руды кодируются как в v8, затем записываются индексированные предметные слоты с состояниями stack/instance в кодировке v8. Единственный allocator из секции v8 относится к обоим инвентарям. У них общий registry; индивидуальные ID уникальны во всей сессии.

Сохраняются мир, ownership и ID блоков, порода и руда, GRIT с точной рудой, геологический профиль, Sandbox Inventory и allocator. Коллайдер должен помещаться в мире с учётом фактической позы; пересечение материала допустимо. Координаты, направление, поза, скорости, lifecycle и режим гистерезиса плавания восстанавливаются напрямую. Grounded, overlap, доля погребения и погружение вычисляются без физического тика. BURIED пересчитывается только на следующем физическом тике. Сохранение CRUSHED отклоняется до публикации файла; загрузка CRUSHED недопустима. Смерть, могила и respawn не добавлены.

До публикации проверяются версия, границы, CRC, ownership, значения enum, конечность чисел, capacity, состояния предметов, registry, allocator и уникальность instance ID. Запись по пути использует атомарную замену; ошибка чтения не заменяет текущую сессию. Поддержка старых форматов — best effort согласно политике Pre-Alpha.

Положение камеры, выбранное действие, удерживаемый ввод, активные mining/collect/dump, счётчики удержания, overlay, RNG и временные состояния контроллеров не сохраняются. После загрузки нужен новый ввод. Побитный replay и точное продолжение всей симуляции не гарантируются. Само сохранение и загрузка не выполняют физический тик.

## Проверки и приёмка

В Windows с процессным окружением Corretto 25.0.5 по `AGENTS.md` прошли следующие команды:

```powershell
.\gradlew.bat test --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.PlayerFoundationTest --tests miningsim.BurialTest --tests miningsim.ProceduralPlayerSpawnTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.RockIdentityTest --tests miningsim.block.OreContentTest --tests miningsim.block.PhysicalExtractionTest --tests miningsim.generation.WorldBackgroundTest
.\gradlew.bat test --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.PlayerToolbarStabilizationTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.PlayerCollectInputTest --tests miningsim.PlayerDumpInputTest --tests miningsim.block.InventoryPersistenceV7Test --tests miningsim.generation.WorldBackgroundTest
.\gradlew.bat test --tests miningsim.PlayerPersistenceIntegrationTest --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.PlayerToolbarStabilizationTest
.\gradlew.bat test build
```

Первый полный прогон выявил восемь несовместимых исторических фикстур и ожиданий; после исправления итоговый полный прогон прошёл. Агент GUI не запускал. Ожидается ручная приёмка пользователем: на 4×4 проверяются оба инвентаря и режима, присед и вода, BURIED/шаг, отказ CRUSHED, прерывание ввода и повреждённые файлы; на 8×8 — представительное сохранение игрока, инвентаря, режима, паузы и материалов.
