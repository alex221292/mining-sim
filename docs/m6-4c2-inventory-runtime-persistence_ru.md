# M6.4c.2 — Runtime Integration & Persistence (работа не завершена)

Этап не завершён. Fixed-block-сессия использует один `Inventory` в потоке-владельце для сбора и выгрузки; сохранён действующий порядок кандидатов и тика. Клетка переносится после проверки мира, observer, ревизии и инвентаря. Inventory учитывает общие целочисленные бюджеты массы и объёма; сыпучие материалы не занимают предметные слоты. Существующие HUD-сводки не копируют фракции. Полный snapshot используется для сохранения.

MSIM v7 сейчас записывает вместимость, точные сыпучие фракции, индексированные предметные слоты с типизированным состоянием и состояние allocator сессии; физические агрегаты пересчитываются. Загрузка предметов требует соответствующий `ItemRegistry` через перегрузку для потока. Сессия привязывает инвентарь к одному владельцу и принимает только уже выданные ID экземпляров. Сессионная идентичность и формат сохранения требуют дополнительной проверки и review. Исторические readers пока сохранены; обратная совместимость не требуется политикой Pre-Alpha.

Функциональные сценарии A–W покрыты перечисленными ниже тестами. Сравнения производительности и итоговый review остаются незавершёнными; это не приёмка этапа. GUI не запускался, ручная приёмка ожидается.

### Промежуточная матрица A–W

| Сценарии | Существующие проверки / пробелы |
| --- | --- |
| A–C | `CollectionControllerTest.queueAndBarrierDoNotCollectAndTicksAreBounded`, `MaterialDumpTest.allSevenMaterialsAndRepeatedCollection`, `MaterialDumpTest.repeatedMixedOreCyclesPreserveAveragesAndFractions`. |
| D–G | `InventoryRuntimeTest.limitedCapacityCollectDumpAndRefusal`, `volumeLimitLeavesCellIntact`, `itemMassSharesBudgetWhileFullItemSlotsDoNotBlockBulk`, `controllerSkipsTooHeavyCandidateAndCollectsLighterOne`. |
| H–J | `InventoryRuntimeTest.allReachableTransferRefusalsPreserveWorldInventoryAndActivity`, `MaterialCollectionTest.componentTotalOverflowIsAtomic`, `MaterialDumpTest.observersOwnershipAndRevision`; `INVALID` при выгрузке означает нарушение внутренних инвариантов, а не достижимый штатный отказ. |
| K–L | `MaterialDumpTest.allRocksAndMulticomponentOresSurviveFullCycle`, `miningCollectionDumpAndRecollectionBothBlockSizes`, `CollectionControllerTest.queueAndBarrierDoNotCollectAndTicksAreBounded`, `SandboxInputTest.canceledAndConfirmedReplacementsStopAndIsolateCollection`. |
| M–Q | `CollectionPersistenceTest.allMaterialsCompositionsAndBothSizesRoundTrip`, `InventoryPersistenceV7Test.sparseSlotsCapacityAllocatorAndBulkRoundTrip`, `exhaustedAllocatorAndLimitedBudgetRemainExactAfterLoad`, `removedInstanceDoesNotRewindAllocatorAcrossSave`, `sessionRequiresIssuedIdAndDoesNotReuseAllocator`. |
| R–S | `CollectionPersistenceTest.corruptSectionsAreRejectedWithoutMutatingExistingSession`, `InventoryPersistenceV7Test.allocatorAndCapacityMustMatchSavedContents`, `duplicateInstancesAndInvalidComponentAreRejected`, `invalidCapacityAndAllocatorWithValidChecksumAreRejected`, `malformedItemRecordsWithValidChecksumAreRejected`. |
| T–U | `SandboxInputTest.cancelAndConfirmReplacementWithIndividualItems`, `canceledAndConfirmedReplacementsStopAndIsolateCollection`, `MaterialDumpTest.identicalQueuedTicksReplayAndFall`, `InventoryPersistenceV7Test.largeExactInventoryRoundTripsAndRetainsDumpOrder`. |
| V | `InventoryPersistenceV7Test.largeExactInventoryRoundTripsAndRetainsDumpOrder`: 50 000 клеток, 10 000 фракций, сводка, сохранение, выгрузка и повторный сбор. |
| W | Полный набор прошёл на checkpoint; повторить после финальных изменений. |

Исследовательский `gradlew.bat dumpBenchmark` в сопоставимых с baseline условиях (128×97, 4×4, 200 прогревочных и 1000 измерительных тиков): среднее baseline / текущий вариант, мс: inactive 0,020 / 0,020; active 0,102 / 0,106; 10 000 фракций 0,090 / 0,087; blocked 0,025 / 0,026. Это одиночные запуски с изменяющимся состоянием мира, а не доказательство отсутствия регрессии всего движка. Остальные обязательные сравнительные сценарии не выполнены.

`gradlew.bat worldGenerationBenchmark`, Windows, Corretto 25.0.5, мир 800×401, seed 12345, 120 ранних тиков и 20 прогревочных / 100 измерительных установившихся тиков, один запуск: 8×8 ранние mean/p95/max 3,019/7,988/13,850 мс, установившиеся 2,604/3,801/4,139 мс; 4×4 ранние 5,013/6,752/7,691 мс, установившиеся 5,202/6,852/8,716 мс. Это полные физические тики без отрисовки. Сопоставимый baseline M6.4c.2 для этого benchmark не измерен; сравнения с историческими этапами не являются контролируемыми. JIT, изменение активности и нагрузка ОС ограничивают интерпретацию.

`gradlew.bat inventoryPersistenceBenchmark`, in-memory мир 128×97, 50 000 клеток в 10 000 фракциях, 5 прогревочных и 20 измерительных round-trip: 152 510 байт, среднее запись/чтение 1,311/40,338 мс до устранения повторного восстановления bulk и 1,219/23,945 мс после, отдельные одиночные запуски. Baseline M6.4c.2 не измерялся; результаты исследовательские, зависят от JIT.

Дополнительный последовательный baseline → feature `worldGenerationBenchmark` при тех же 800×401 и seed: установившиеся 8×8 mean/p95/max 2,044/2,113/2,270 → 2,051/2,094/2,701 мс; 4×4 4,339/4,693/6,201 → 4,875/6,687/8,944 мс. Ранние 8×8 2,971/6,911/13,428 → 3,057/8,437/15,080; 4×4 4,878/6,500/8,152 → 6,039/10,840/11,936 мс. Рост для 4×4 раскрывается; одиночные запуски подвержены JIT, GC и нагрузке ОС и не доказывают причину.

Компактная сводка: baseline `physicalSummaryBenchmark` и feature `inventorySummaryBenchmark`, 20 000 прогревочных и 100 000 измерительных итераций, 50 000 клеток. Сводка store → Inventory, нс/операцию: одна фракция 317,3 → 316,4, 10 000 фракций 142,2 → 202,1; сводка + физические величины 202,7 → 202,2 и 203,4 → 343,0. Отдельные процессы и одиночные запуски шумны; видимое увеличение для многих фракций требует дополнительной проверки, а не утверждения отсутствия регрессии.

Повтор feature дал сводку 302,9/140,6 нс и сводку с физическими величинами 197,5/211,6 нс для одной/10 000 фракций: первое увеличение сводки не повторилось. В том же повторе 4×4 ранние тики составили 5,057/7,250/10,026, установившиеся 5,324/7,811/10,642 мс; увеличение установившихся относительно одиночного baseline сохранилось. Код неактивного тика в соответствующем пути не менялся; шум времени, JVM и ОС не позволяет установить причину или исключить регрессию.

## Ручная приёмка — только пользователь, ожидается

На 8×8: собрать все семь материалов; добыть и собрать рудную породу; частично и полностью выгрузить; собрать повторно; проверить массу, объём и концентрации; переключить режимы; проверить паузу и одиночный шаг; сохранить/загрузить v7 и продолжить сбор/выгрузку; создать и сгенерировать мир; отменить замену сессии; проверить процедурный мир. На 4×4 кратко проверить добычу, сбор, выгрузку и save/load. Ограниченная вместимость, слоты и allocator проверяются headless-тестами.
