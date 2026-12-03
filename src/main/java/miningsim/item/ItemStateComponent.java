package miningsim.item;

/** Closed set of immutable state values; bounds are checked against the definition. */
public sealed interface ItemStateComponent permits DurabilityState, ChargeState { }
