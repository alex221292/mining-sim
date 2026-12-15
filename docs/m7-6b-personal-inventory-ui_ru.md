# M7.6b — Личный инвентарь и цель каталога

Реализовано; ручная приёмка пользователя ожидается. I и Inventory открывают read-only Sandbox Inventory в SANDBOX и Player Inventory в PLAYER. Escape и X закрывают окно. Лимиты игрока — 50 кг, 40 л и 20 предметных слотов; sandbox остаётся неограниченным. Детали предметов и сводка сыпучих материалов используют существующее представление инвентаря. Операции с предметами не реализованы.

K открывает технический каталог только в SANDBOX. По умолчанию цель — Sandbox; Player доступен при наличии персонажа. I и K переключают окна sandbox без возобновления физики. Открытие завершает взаимодействие, очищает ввод и выполняет barrier команд на owner-thread без физического тика; закрытие восстанавливает прежнюю паузу и фокус. Смена режима при открытом окне заблокирована.

Каталог делегирует добавление сессии на owner-thread и использует общий allocator ID. Для игрока учитываются все лимиты с сообщением о частичном добавлении или отказе. Идентичность сессии и инвентаря персонажа повторно проверяется на owner-thread; устаревшая цель отклоняется без расхода ID и перенаправления предметов. Подтверждение удаления персонажа и замены сессии сохраняет правила M7.6a. MSIM v7 и сохранение персонажа не изменены. Переносы, использование, экипировка, добыча игроком и наполнение сыпучими материалами вне объёма.

## Проверки

На Corretto 25.0.5 успешно выполнена команда `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.ItemCatalogPanelTest --tests miningsim.SandboxInputTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.ItemSpawnTest --tests miningsim.block.InventoryPersistenceV7Test --tests miningsim.PlayerToolbarStabilizationTest`. Первый полный `gradlew.bat test build` выявил устаревшее предположение в `PlayerSessionMovementTest`, что окно инвентаря в PLAYER не открывается; тест обновлён под новый контракт. После этого прошли `gradlew.bat test --tests miningsim.PlayerSessionMovementTest --tests miningsim.SandboxInputTest --tests miningsim.block.PlayerInventoryTest` и полный `gradlew.bat test build`. GUI принимает пользователь; агент не запускал GUI или benchmark.
