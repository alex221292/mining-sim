# M7.7d — Player Dump

Реализован и проверен headless; пользовательская приёмка ожидается. В PLAYER действие выбирается кнопкой Dump или F6. Явно выберите непустой сыпучий стак личного инвентаря и удерживайте ЛКМ. Одна клетка переносится после 12 последовательных физических тиков. При исчерпании выбор сбрасывается, другой стак автоматически не выбирается. Инвентарь песочницы отдельный; в SANDBOX сохраняются радиус 3 и четыре клетки за тик.

Цель — центр клетки. Точка взаимодействия стоя и присев, включительная дистанция 15 клеток, прозрачность AIR/WATER и правила прохождения углов и линий сетки соответствуют [M7.7a](m7-7a-reach-accessibility_ru.md). Сама цель должна быть AIR без владельца fixed block; положительное пересечение с текущим AABB персонажа запрещено, касание разрешено. Опора не требуется. Проверки выполняются на owner-thread; предварительный курсор не является разрешением. После отмены требуется отпустить и вновь нажать кнопку.

Существующий атомарный `MaterialDump` переносит одну клетку SAND, SOIL, GRAVEL или rock GRIT с точной рудной фракцией из личного инвентаря. Команды, блоки, mining, collection и dump выполняются перед клеточной симуляцией и обновлением персонажа; гранула может упасть в том же тике. Предметы, экипировка и сохранение персонажа вне объёма.

## Проверки

В Windows с локальным для процесса Corretto 25.0.5 по `AGENTS.md` успешно выполнены:

```powershell
.\gradlew.bat test --tests miningsim.PlayerDumpInputTest --tests miningsim.block.PlayerDumpTest --tests miningsim.PlayerCollectInputTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.MaterialDumpTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.block.PlayerMiningTest --tests miningsim.player.BlockAccessibilityTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.FixedSessionIOTest
.\gradlew.bat test build
```

Первый полный запуск с тайм-аутом 120 секунд был прерван по времени; следующий с увеличенным тайм-аутом завершился успешно. Бенчмарк и GUI не запускались. Ручную приёмку 4×4 и 8×8 проводит пользователь.
