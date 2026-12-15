# M7.6a — Основа личного инвентаря

Реализовано; ручные проверки пользователя пройдены. При успешном ручном или процедурном spawn создаётся пустой принадлежащий сессии `Inventory` персонажа с лимитами 50 кг, 40 л и 20 предметных слотов. Сыпучие материалы расходуют массу и объём, но не слоты; точные фракции руды учитываются существующими правилами. Sandbox Inventory остаётся отдельным и сохраняет свои ограничения и persistence. Оба хранилища используют общий каталог и allocator ID; таблица владения сессии отклоняет ID, уже принадлежащий любому из них. Удаление экземпляра освобождает владение без отката allocator. Удалённый инвентарь персонажа не принимает новое содержимое.

BURIED и CRUSHED не изменяют инвентарь. Удаление персонажа с пустым инвентарём не требует подтверждения; для непустого UI явно предупреждает об удалении персонажа и содержимого. На owner-thread после предшествующих команд повторно сравниваются сам инвентарь и снимок содержимого; устаревшее подтверждение отклоняется. Предметы не появляются в мире и не переносятся в sandbox. Предупреждения о замене сессии явно упоминают непустой инвентарь персонажа. Отмена сохраняет сессию. Новый персонаж получает пустой инвентарь.

UI инвентаря персонажа, выбор цели каталога, игровое наполнение и выгрузка, переносы, экипировка и сохранение персонажа не реализованы. MSIM v7 не изменён; сохранение при наличии персонажа по-прежнему отклоняется. GUI проверяет пользователь: преимущественно 4×4, выборочно spawn/удаление на 8×8. Непустые случаи до M7.6b проверяются headless.

## Ручные проверки пользователя

Пользователь сообщил, что все предложенные ручные проверки пройдены. Это преимущественно регрессионные проверки; непосредственно наблюдаемое новое поведение — удаление персонажа с пустым инвентарём. Содержимое инвентаря, ограничения, владение и подтверждение удаления непустого инвентаря проверены headless; интерактивная проверка непустых случаев отложена до M7.6b.

## Автоматические проверки

В Windows для каждого запуска Gradle использовалось локальное для процесса окружение Corretto 25.0.5 из `AGENTS.md`. Фактически выполнены и успешно завершились следующие focused-команды:

```powershell
.\gradlew.bat test --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.InventoryPersistenceV7Test --tests miningsim.ProceduralPlayerSpawnTest
.\gradlew.bat test --tests miningsim.PlayerToolbarStabilizationTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.SandboxInputTest
.\gradlew.bat test --tests miningsim.block.PlayerInventoryTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerToolbarStabilizationTest
.\gradlew.bat test --tests miningsim.block.PlayerInventoryTest --tests miningsim.BurialTest --tests miningsim.CrushingTest --tests miningsim.SandboxInputTest --tests miningsim.ProceduralPlayerSpawnTest --tests miningsim.block.InventoryPersistenceV7Test
.\gradlew.bat test --tests miningsim.block.PlayerInventoryTest --tests miningsim.ProceduralPlayerSpawnTest
.\gradlew.bat test --tests miningsim.SandboxInputTest --tests miningsim.PlayerToolbarStabilizationTest --tests miningsim.block.PlayerInventoryTest
```

Первая попытка `.\gradlew.bat test build` завершилась по тайм-ауту через 120 секунд; до тайм-аута был зафиксирован отказ `PlayerToolbarStabilizationTest.rapidSpawnRemoveActionsStayConsistent`. Регрессия очереди команд исправлена, focused-тесты прошли. Последующие полные запуски `.\gradlew.bat test build` завершились успешно, включая финальный после последнего изменения кода (4 минуты 16 секунд). Агент GUI не запускал.
