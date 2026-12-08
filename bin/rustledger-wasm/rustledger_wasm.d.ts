/* tslint:disable */
/* eslint-disable */

/**
 * A parsed and validated ledger that caches the parse result.
 * Use this class when you need to perform multiple operations on the same
 * source without re-parsing each time.
 */
export class ParsedLedger {
    constructor(source: string);
    free(): void;

    /** Check if the ledger is valid (no parse or validation errors). */
    isValid(): boolean;

    /** Get all errors (parse + validation). */
    getErrors(): BeancountError[];

    /** Get parse errors only. */
    getParseErrors(): BeancountError[];

    /** Get validation errors only. */
    getValidationErrors(): BeancountError[];

    /** Get the parsed directives. */
    getDirectives(): DirectiveJson[];

    /** Get the ledger options. */
    getOptions(): LedgerOptions;

    /** Get the number of directives. */
    directiveCount(): number;

    /**
     * Run a BQL query on this ledger. Refuses (no columns, the load's errors)
     * when the source failed to parse or a transaction failed to book; otherwise
     * answers, `errors` leading with the load's other errors (a plugin's, an
     * unresolved include's) and option diagnostics. Validation errors are in
     * getErrors().
     */
    query(queryStr: string): QueryResult;

    /** Get account balances (shorthand for query("BALANCES")). */
    balances(): QueryResult;

    /** Format the ledger source. */
    format(): FormatResult;

    /** Expand pad directives. */
    expandPads(): PadResult;

    /** Run a native plugin on this ledger. */
    runPlugin(pluginName: string): PluginResult;

    // =========================================================================
    // Editor Integration (LSP-like features)
    // =========================================================================

    /** Get completions at the given position. */
    getCompletions(line: number, character: number): EditorCompletionResult;

    /** Get hover information at the given position. */
    getHoverInfo(line: number, character: number): EditorHoverInfo | null;

    /** Get the definition location for the symbol at the given position. */
    getDefinition(line: number, character: number): EditorLocation | null;

    /** Get all document symbols for the outline view. */
    getDocumentSymbols(): EditorDocumentSymbol[];

    /** Find all references to the symbol at the given position. */
    getReferences(line: number, character: number): EditorReferencesResult | null;

    /** Serialize this ledger to a compact binary blob for caching. */
    serialize(): Uint8Array;

    /**
     * Restore a ParsedLedger from cached bytes.
     * The source must be the same text used when the cache was created.
     * Throws if the bytes are invalid or from a different library version.
     */
    static fromCache(bytes: Uint8Array, source: string): ParsedLedger;
}

/**
 * A fully processed multi-file ledger for queries and validation.
 * Use this class for ledgers spanning multiple files with include directives.
 * For single-file ledgers with editor features, use ParsedLedger instead.
 */
export class Ledger {
    free(): void;

    /** Create from multiple files with include resolution. */
    static fromFiles(files: FileMap, entryPoint: string): Ledger;

    /** Check if the ledger is valid (no errors). */
    isValid(): boolean;

    /** Get all errors. */
    getErrors(): BeancountError[];

    /** Get the parsed directives. */
    getDirectives(): DirectiveJson[];

    /** Get the ledger options. */
    getOptions(): LedgerOptions;

    /** Get the number of directives. */
    directiveCount(): number;

    /**
     * Run a BQL query on this ledger. Refuses (no columns, the ledger's errors)
     * when a file failed to parse, could not be read or decrypted, or a
     * transaction failed to book; otherwise answers, `errors` leading with the
     * ledger's other errors (a missing include, a plugin's, a failed assertion).
     */
    query(queryStr: string): QueryResult;

    /** Get account balances (shorthand for query("BALANCES")). */
    balances(): QueryResult;

    /** Expand pad directives. */
    expandPads(): PadResult;

    /** Run a native plugin on this ledger. */
    runPlugin(pluginName: string): PluginResult;

    /** Get completions using cross-file data. Pass the source of the file being edited. */
    getCompletions(source: string, line: number, character: number): EditorCompletionResult;

    /** Serialize this ledger to a compact binary blob for caching. */
    serialize(): Uint8Array;

    /**
     * Restore a Ledger from cached bytes.
     * Throws if the bytes are invalid or from a different library version.
     */
    static fromCache(bytes: Uint8Array): Ledger;
}

// =============================================================================
// Multi-File API (for WASM environments without filesystem access)
// =============================================================================

/** Map of file paths to their contents. */
export type FileMap = Record<string, string>;

/**
 * Parse multiple Beancount files with include resolution.
 *
 * @param files - Object mapping file paths to their contents
 * @param entryPoint - The main file to start loading from (must exist in files)
 * @returns ParseResult with the combined ledger from all files
 *
 * @example
 * const result = parseMultiFile({
 *   "main.beancount": 'include "accounts.beancount"',
 *   "accounts.beancount": "2024-01-01 open Assets:Bank USD"
 * }, "main.beancount");
 */
export function parseMultiFile(files: FileMap, entryPoint: string): ParseResult;

/**
 * Validate multiple Beancount files with include resolution.
 *
 * @param files - Object mapping file paths to their contents
 * @param entryPoint - The main file to start loading from (must exist in files)
 * @returns ValidationResult indicating whether the combined ledger is valid
 */
export function validateMultiFile(files: FileMap, entryPoint: string): ValidationResult;

/**
 * Run a BQL query on multiple Beancount files.
 *
 * @param files - Object mapping file paths to their contents
 * @param entryPoint - The main file to start loading from (must exist in files)
 * @param query - The BQL query string to execute
 * @returns QueryResult with columns, rows, and any errors
 */
export function queryMultiFile(files: FileMap, entryPoint: string, query: string): QueryResult;

/**
 * Compute a SHA-256 fingerprint of one or more source strings.
 *
 * Returns a lowercase hex string. Store alongside serialized ledger bytes
 * and compare on next load; if the fingerprint changed, discard the cache.
 *
 * @param sources - Array of source strings
 * @returns Lowercase hex SHA-256 hash
 */
export function hashSources(sources: string[]): string;


// AUTO-GENERATED -- DO NOT EDIT.
//
// This file is regenerated by `scripts/regen-bindings.sh` from the
// Rust DTOs in `crates/rustledger-wasm/src/types.rs`. Run the script
// after changing any DTO; CI fails if this file drifts from the
// generator output. See ADR-0004 (#1218) for the design.

/**
 * Amount value for serialization.
 */
export type AmountValue = {
    /**
     * The number as a string.
     */
    number: string;
    /**
     * The currency.
     */
    currency: string;
};

/**
 * An error with source location.
 *
 * **Renamed to `BeancountError` on the TS side** to avoid shadowing
 * the JS-builtin `Error` type. The Rust struct keeps the shorter
 * `Error` name for internal use; the rename is applied via
 * `#[ts(rename = ...)]` so consumers see a non-shadowing name.
 */
export type BeancountError = {
    /**
     * Error message.
     */
    message: string;
    /**
     * Stable error code (e.g. `"P0001"` for a parse error, `"E3001"` for a
     * validation error). `null` for errors without a code (generic processing
     * / query / plugin errors). Lets consumers branch on error type instead of
     * matching on message text.
     */
    code: string | null;
    /**
     * Processing phase that produced the error: typically `"parse"`,
     * `"validate"`, `"plugin"`, or `"lint"`. `null` when not
     * attributable to a phase. The set is open (the loader phase is a free
     * string), so the TS type is a union of the known values plus `string` —
     * consumers get autocomplete on the common phases without rejecting others.
     */
    phase: "parse" | "validate" | "plugin" | "lint" | (string & {}) | null;
    /**
     * Actionable hint for fixing the error, when one is available. `null`
     * otherwise.
     */
    hint: string | null;
    /**
     * Source file the error came from (multi-file ledgers). `null` for the
     * single-source WASM entry points (`parse`, `check`, …).
     */
    file: string | null;
    /**
     * Start line (1-based). `null` when the error has no source
     * location (e.g. validation errors not tied to a span). Field is
     * always present on the wire (no `skip_serializing_if`); see the
     * struct-level `schemars(extend)` for the required-and-nullable
     * rationale. `range(min = 1)` enforces the 1-based documented
     * contract on the JSON Schema side (schemars defaults to
     * `minimum: 0` for u32).
     */
    line: number | null;
    /**
     * Start column (1-based). `null` when the error has no source
     * location. See `line` above for `range` rationale.
     */
    column: number | null;
    /**
     * End line (1-based) of the error span. `null` when no span. See `line`.
     */
    end_line: number | null;
    /**
     * End column (1-based) of the error span. `null` when no span. See `line`.
     */
    end_column: number | null;
    /**
     * Error severity.
     */
    severity: Severity;
};

/**
 * A cell value that serializes properly to JavaScript.
 *
 * Uses untagged serialization to produce clean JSON output.
 */
export type CellValue =
| null
| string
| number
| boolean
| { number: string; currency: string }
| { units: AmountValue; cost?: CostValue }
| { positions: Array<PositionValue> }
| Array<string>
| Array<CellValue>
| { [key in string]: CellValue };

/**
 * BQL completion suggestion for WASM.
 */
export type CompletionJson = {
    /**
     * The completion text to insert.
     */
    text: string;
    /**
     * Category: keyword, function, column, operator, literal.
     */
    category: string;
    /**
     * Optional description/documentation.
     */
    description?: string;
};

/**
 * The kind of a completion item.
 */
export type CompletionKind =
| "keyword"
| "account"
| "accountsegment"
| "currency"
| "payee"
| "date"
| "text"
| "tag"
| "link";

/**
 * Result of BQL completion request.
 */
export type CompletionResultJson = {
    /**
     * List of completions.
     */
    completions: Array<CompletionJson>;
    /**
     * Current context for debugging.
     */
    context: string;
};

/**
 * Wire-format of the numeric component of a [`PostingCostJson`].
 *
 * Mirrors `rustledger_core::CostNumber` on the wire so JS consumers
 * see the same mutual exclusion the host enforces. Use the `kind`
 * field as the discriminator.
 */
export type CostNumberJson =
| {
    kind: "per_unit";
    /**
     * Per-unit value.
     */
    value: string;
}
| {
    kind: "total";
    /**
     * Total value.
     */
    value: string;
}
| {
    kind: "compound";
    /**
     * Per-unit component (zero when omitted).
     */
    per_unit: string;
    /**
     * Lump-total component (zero when omitted).
     */
    total: string;
}
| {
    kind: "per_unit_from_total";
    /**
     * Derived per-unit.
     */
    per_unit: string;
    /**
     * Source total.
     */
    total: string;
};

/**
 * Cost value for serialization.
 */
export type CostValue = {
    /**
     * Cost per unit.
     */
    number: string;
    /**
     * Cost currency.
     */
    currency: string;
    /**
     * Acquisition date.
     */
    date?: string;
    /**
     * Lot label.
     */
    label?: string;
};

/**
 * A directive in JSON-serializable form.
 *
 * Each variant corresponds to a Beancount directive type, with fields
 * representing the directive's data in a JavaScript-friendly format.
 *
 * All variants carry a `meta` field with user-defined key/value
 * metadata from the source (issue #1168). Empty metadata serializes
 * as an absent field, so existing consumers continue to see the
 * pre-#1168 shape on directives without explicit metadata.
 */
export type DirectiveJson =
| {
    type: "transaction";
    date: string;
    flag: string;
    /**
     * Optional payee. Mirrors FFI-WASI's shape: absent on the
     * wire when `None` (closes #1221).
     */
    payee?: string;
    /**
     * Optional narration. Empty narrations are normalized to
     * `None` in `convert.rs` so the field is absent on the wire
     * in the empty case -- matches FFI-WASI's pattern (#1221).
     */
    narration?: string;
    tags: Array<string>;
    links: Array<string>;
    postings: Array<PostingJson>;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "balance";
    date: string;
    account: string;
    amount: AmountValue;
    /**
     * Explicit tolerance from the `~ 0.01` annotation, stringified.
     * Mirrors `rustledger_core::Balance::tolerance`.
     */
    tolerance?: string;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "open";
    date: string;
    account: string;
    currencies: Array<string>;
    booking?: string;
    meta?: { [key in string]: MetaValueJson };
}
| { type: "close"; date: string; account: string; meta?: { [key in string]: MetaValueJson } }
| { type: "commodity"; date: string; currency: string; meta?: { [key in string]: MetaValueJson } }
| {
    type: "pad";
    date: string;
    account: string;
    source_account: string;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "event";
    date: string;
    event_type: string;
    value: string;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "note";
    date: string;
    account: string;
    comment: string;
    /**
     * Tags attached to the note, its own and a `pushtag` block's
     * (issue #2573).
     */
    tags?: Array<string>;
    /**
     * Links attached to the note (issue #2573).
     */
    links?: Array<string>;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "document";
    date: string;
    account: string;
    path: string;
    /**
     * Tags attached to the document directive (issue #1144).
     */
    tags?: Array<string>;
    /**
     * Links attached to the document directive (issue #1144).
     */
    links?: Array<string>;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "price";
    date: string;
    currency: string;
    amount: AmountValue;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "query";
    date: string;
    name: string;
    query_string: string;
    meta?: { [key in string]: MetaValueJson };
}
| {
    type: "custom";
    date: string;
    custom_type: string;
    /**
     * Positional values after the `custom TYPE` keyword. Each
     * entry is a [`TypedValueJson`] (`{type, value}`) — the
     * tagged shape preserves the host `MetaValue` variant tag so
     * JS consumers can distinguish a `Date` from a `String` from
     * an `Account` (closes #1207). Mirrors FFI-WASI's
     * `Vec<TypedValue>` exactly.
     */
    values?: Array<TypedValueJson>;
    meta?: { [key in string]: MetaValueJson };
};

/**
 * A completion item for Beancount source editing.
 */
export type EditorCompletion = {
    /**
     * The label to display in the completion list.
     */
    label: string;
    /**
     * The kind of completion item.
     */
    kind: CompletionKind;
    /**
     * A human-readable string with additional information.
     */
    detail?: string;
    /**
     * The text to insert when this completion is selected.
     */
    insert_text?: string;
};

/**
 * Result of a completion request.
 */
export type EditorCompletionResult = {
    /**
     * The completions.
     */
    completions: Array<EditorCompletion>;
    /**
     * The detected context.
     */
    context: string;
};

/**
 * A document symbol for the outline view.
 */
export type EditorDocumentSymbol = {
    /**
     * The name of this symbol.
     */
    name: string;
    /**
     * More detail for this symbol.
     */
    detail?: string;
    /**
     * The kind of this symbol.
     */
    kind: SymbolKind;
    /**
     * The range enclosing this symbol.
     */
    range: EditorRange;
    /**
     * Children of this symbol (e.g., postings in a transaction).
     */
    children?: Array<EditorDocumentSymbol>;
    /**
     * Whether this symbol is deprecated (e.g., closed account).
     */
    deprecated?: boolean;
};

/**
 * Hover information for a symbol.
 */
export type EditorHoverInfo = {
    /**
     * The hover content (Markdown formatted).
     */
    contents: string;
    /**
     * The range of the hovered symbol (optional).
     */
    range?: EditorRange;
};

/**
 * A location in the document.
 */
export type EditorLocation = {
    /**
     * Line number (0-based).
     */
    line: number;
    /**
     * Character offset (0-based).
     */
    character: number;
};

/**
 * A range in the document.
 */
export type EditorRange = {
    /**
     * Start line (0-based).
     */
    start_line: number;
    /**
     * Start character (0-based).
     */
    start_character: number;
    /**
     * End line (0-based).
     */
    end_line: number;
    /**
     * End character (0-based).
     */
    end_character: number;
};

/**
 * A reference to a symbol in the document.
 */
export type EditorReference = {
    /**
     * The range of this reference.
     */
    range: EditorRange;
    /**
     * The kind of reference.
     */
    kind: ReferenceKind;
    /**
     * Whether this is the defining occurrence.
     */
    is_definition: boolean;
    /**
     * Human-readable context (e.g., directive type).
     */
    context?: string;
};

/**
 * Result of a find-references request.
 */
export type EditorReferencesResult = {
    /**
     * The symbol being searched for.
     */
    symbol: string;
    /**
     * The kind of symbol.
     */
    kind: ReferenceKind;
    /**
     * All references found.
     */
    references: Array<EditorReference>;
};

/**
 * Result of formatting.
 */
export type FormatResult = {
    /**
     * Formatted source (if successful). Emitted as JSON `null` on
     * failure; no `skip_serializing_if`, so the field is always
     * present on the wire.
     */
    formatted: string | null;
    /**
     * Format errors.
     */
    errors: Array<BeancountError>;
};

/**
 * A parsed Beancount ledger.
 *
 * **Renamed to `LedgerJson` on the TS side** to avoid colliding with
 * the wasm-bindgen-exported `Ledger` class (the runtime wrapper that
 * owns the parsed data). `LedgerJson` is the wire shape; `Ledger` is
 * the class consumers instantiate via `Ledger.fromFiles(...)`. The
 * Rust struct keeps the shorter name for internal use; the rename
 * is applied via `#[ts(rename = ...)]`.
 */
export type LedgerJson = {
    /**
     * All directives in the ledger.
     */
    directives: Array<DirectiveJson>;
    /**
     * Ledger options.
     */
    options: LedgerOptions;
};

/**
 * Ledger options.
 */
export type LedgerOptions = {
    /**
     * Operating currencies.
     */
    operating_currencies: Array<string>;
    /**
     * Ledger title. Emitted as JSON `null` when no title is set
     * (no `skip_serializing_if`; field is always present on the
     * wire). TS: `string | null`, not `title?`. The required-and-
     * nullable wire contract is enforced via the `schemars(extend)`
     * on the struct itself; see `ParseResult` for the rationale.
     */
    title: string | null;
};

/**
 * Metadata-value wire format for WASM consumers.
 *
 * **JSON output is byte-equivalent to FFI-WASI's
 * `meta_value_to_json`** — JS clients writing portable code see
 * identical metadata values from both bindings. The Rust-side
 * types are independent though: FFI-WASI emits
 * `serde_json::Value` (untyped), this crate emits a typed enum.
 * Unifying the source-of-truth is tracked by issue #1200 item 2.
 *
 * The host's [`rustledger_core::MetaValue`] is richer than the wire
 * type — `Account`/`Currency`/`Tag`/`Link`/`Date`/`Number` all
 * flatten to JSON strings here, matching FFI-WASI behavior. JS
 * consumers that need the strong type info should query the host
 * via a typed API; this enum is the lossy-but-portable view.
 *
 * Untagged on the wire: `"hello"` serializes as a string,
 * `true` as a boolean, `null` as null, and an [`AmountValue`]
 * `{number,currency}` as a plain object. The TypeScript union is
 * `Record<string, string | boolean | {number, currency} | null>` —
 * no raw JSON number arm because `MetaValue::Number` (`Decimal`)
 * stringifies to preserve precision. Issue #1168 proposed
 * `string | number | boolean | null`; we substitute the
 * `{number,currency}` shape for `number` so cost-bearing metadata
 * round-trips cleanly and so JS numeric literals don't silently
 * alias into the wire (see the `meta_value_json_rejects_raw_json_number`
 * test).
 */
export type MetaValueJson =
| string
| boolean
| {
    /**
     * The decimal quantity, stringified for precision.
     */
    number: string;
    /**
     * The currency code.
     */
    currency: string;
}
| null;

/**
 * Result of pad expansion.
 */
export type PadResult = {
    /**
     * The original directives, verbatim. `Pad` directives are NOT
     * removed — consumers wanting a pads-removed view should
     * filter on directive type. The `padding_transactions` field
     * carries the synthesized P-flag transactions separately.
     */
    directives: Array<DirectiveJson>;
    /**
     * Generated padding transactions (synthesized P-flag, one per
     * pad-balance pair, multi-currency pads produce one per
     * currency).
     */
    padding_transactions: Array<DirectiveJson>;
    /**
     * Pad processing errors (e.g. unused pads with no matching
     * balance assertion).
     */
    errors: Array<BeancountError>;
};

/**
 * Result of parsing a Beancount file.
 */
export type ParseResult = {
    /**
     * The parsed ledger (if successful). Emitted as JSON `null` when
     * parsing failed entirely; no `skip_serializing_if`, so the field
     * is always present on the wire (TS: `Ledger | null`, not
     * `ledger?`). See the `#[schemars(extend(...))]` on the struct
     * itself for the "required-and-nullable" wire-contract enforcement.
     */
    ledger: LedgerJson | null;
    /**
     * Parse errors.
     */
    errors: Array<BeancountError>;
};

/**
 * Plugin information.
 */
export type PluginInfo = {
    /**
     * Plugin name.
     */
    name: string;
    /**
     * Plugin description.
     */
    description: string;
};

/**
 * Result of running a plugin.
 */
export type PluginResult = {
    /**
     * Modified directives.
     */
    directives: Array<DirectiveJson>;
    /**
     * Plugin errors/warnings.
     */
    errors: Array<BeancountError>;
};

/**
 * Position value for serialization.
 */
export type PositionValue = {
    /**
     * The units.
     */
    units: AmountValue;
    /**
     * The lot's cost, absent for a position held without one. Omitted
     * from the JSON rather than `null`, as in a `Position` cell.
     */
    cost?: CostValue;
};

/**
 * A posting cost in JSON-serializable form.
 */
export type PostingCostJson = {
    /**
     * Cost number (per-unit, total, or post-booking pair).
     */
    number?: CostNumberJson;
    /**
     * Cost currency.
     */
    currency?: string;
    /**
     * Acquisition date.
     */
    date?: string;
    /**
     * Lot label.
     */
    label?: string;
};

/**
 * A posting in JSON-serializable form.
 */
export type PostingJson = {
    /**
     * Account name.
     */
    account: string;
    /**
     * Units (amount).
     */
    units?: AmountValue;
    /**
     * Cost specification.
     */
    cost?: PostingCostJson;
    /**
     * Price annotation.
     */
    price?: AmountValue;
    /**
     * Posting-level flag (e.g., `"!"` for pending). Mirrors
     * `rustledger_core::Posting::flag`.
     */
    flag?: string;
    /**
     * Posting-level metadata (issue #1168). Empty when the posting
     * has no explicit metadata.
     */
    meta?: { [key in string]: MetaValueJson };
};

/**
 * Result of a BQL query.
 */
export type QueryResult = {
    /**
     * Column names.
     */
    columns: Array<string>;
    /**
     * Result rows.
     */
    rows: Array<Array<CellValue>>;
    /**
     * The load's errors and warnings, then the query's own.
     *
     * A result with `columns` is an answer, whatever `errors` holds: a query
     * answers over a failed balance assertion, an include of a missing file,
     * a plugin's error or an option diagnostic, and reports them here
     * (#2861, #2882). A refusal (a parse or booking failure, or a query that
     * does not parse or run) has no `columns`. Tell the two apart by
     * `columns`, not by whether `errors` is empty.
     */
    errors: Array<BeancountError>;
};

/**
 * The kind of symbol being referenced.
 */
export type ReferenceKind = "account" | "currency" | "payee";

/**
 * Error severity level.
 */
export type Severity = "error" | "warning";

/**
 * The kind of a symbol.
 */
export type SymbolKind =
| "transaction"
| "account"
| "balance"
| "commodity"
| "posting"
| "pad"
| "event"
| "note"
| "document"
| "price"
| "query"
| "custom";

/**
 * Result of validation.
 */
export type ValidationResult = {
    /**
     * Whether the ledger is valid.
     */
    valid: boolean;
    /**
     * Validation errors.
     */
    errors: Array<BeancountError>;
};

/**
 * Tagged-union value used in `DirectiveJson::Custom`'s `values` field
 * (issue #1207). Narrowed discriminated union -- `switch (v.type)` (or
 * `if (v.type === "amount")`) narrows `v.value` to the right payload
 * shape.
 *
 * **Hand-tuned override** of the auto-generated `TypedValueJson` -- the
 * Rust DTO is a struct, not a tagged enum, so ts-rs can't emit the
 * narrowing on its own. See ADR-0004 (#1218).
 */
export type TypedValueJson =
| { type: "string"; value: string }
| { type: "account"; value: string }
| { type: "currency"; value: string }
| { type: "tag"; value: string }
| { type: "link"; value: string }
| { type: "date"; value: string }
| { type: "number"; value: string }
| { type: "bool"; value: boolean }
| { type: "amount"; value: { number: string; currency: string } }
| { type: "null"; value: null };



/**
 * Calculate account balances.
 *
 * Shorthand for `query(source, "BALANCES")`.
 */
export function balances(source: string): any;

/**
 * Get BQL query completions at cursor position.
 *
 * Returns context-aware completions for the BQL query language.
 */
export function bqlCompletions(partial_query: string, cursor_pos: number): any;

/**
 * Process pad directives and expand them.
 *
 * Returns directives with pad-generated transactions included.
 */
export function expandPads(source: string): any;

/**
 * Format a Beancount source string.
 *
 * Parses and reformats with consistent alignment.
 * Returns a `FormatResult` with the formatted source or errors.
 */
export function format(source: string): any;

/**
 * Compute a SHA-256 fingerprint of one or more source strings.
 *
 * Returns the fingerprint as a lowercase hex string. Store this value
 * alongside serialized ledger bytes and compare on subsequent loads to
 * detect whether the source has changed.
 *
 * Each string is separated by a NUL byte before hashing so that
 * `["ab", "c"]` produces a different fingerprint from `["a", "bc"]`.
 *
 * The fingerprint is order-sensitive: `["a", "b"]` hashes differently
 * from `["b", "a"]`. Callers using an unordered collection should sort
 * by filename first for deterministic results.
 */
export function hashSources(sources: string[]): string;

/**
 * Initialize the WASM module.
 *
 * This sets up panic hooks for better error messages in the browser console.
 * Call this once before using any other functions.
 */
export function init(): void;

/**
 * List available native plugins.
 *
 * Returns an array of `PluginInfo` objects with name and description.
 */
export function listPlugins(): any;

/**
 * Parse a Beancount source string.
 *
 * Returns a `ParseResult` with the parsed ledger and any errors.
 */
export function parse(source: string): any;

/**
 * Parse multiple Beancount files with include resolution.
 *
 * This function accepts a map of file paths to file contents and an entry point,
 * resolving `include` directives across the files. This enables multi-file ledgers
 * in WASM environments where filesystem access is not available.
 *
 * On a clean parse, the returned directives are run through the same processing
 * pipeline as `validateMultiFile` / `queryMultiFile` (sort → synth-plugins →
 * book → regular-plugins, validation excluded), so they are sorted, include
 * plugin-synthesized `Open`/`Document` directives, and have booked amounts —
 * consistent with the other multi-file surfaces. If parsing produced errors, the
 * raw parsed directives are returned instead (the pipeline is not run on a
 * malformed ledger) alongside those errors.
 *
 * # Arguments
 *
 * * `files` - A JavaScript object mapping file paths to their contents.
 *   Example: `{ "main.beancount": "include \"accounts.beancount\"", "accounts.beancount": "..." }`
 * * `entry_point` - The main file to start loading from (must exist in `files`).
 *
 * # Returns
 *
 * A `ParseResult` with the parsed ledger from all files and any errors.
 *
 * # Example (JavaScript)
 *
 * ```javascript
 * const result = parseMultiFile({
 *   "main.beancount": `
 *     include "accounts.beancount"
 *     2024-01-15 * "Coffee"
 *       Expenses:Food  5.00 USD
 *       Assets:Bank
 *   `,
 *   "accounts.beancount": `
 *     2024-01-01 open Assets:Bank USD
 *     2024-01-01 open Expenses:Food USD
 *   `
 * }, "main.beancount");
 * ```
 */
export function parseMultiFile(files: any, entry_point: string): any;

/**
 * Run a BQL query on a Beancount source string.
 *
 * Parses the source, interpolates, then executes the query.
 * Returns a `QueryResult` with columns, rows, and any errors.
 */
export function query(source: string, query_str: string): any;

/**
 * Run a BQL query on multiple Beancount files.
 *
 * Similar to `query`, but accepts multiple files with include resolution.
 *
 * Answers unless a file failed to parse or a transaction failed to book,
 * reporting every load error (an include of a missing file, an include
 * cycle, ...) beside the rows: the rule the file-based query surfaces share
 * (`LoadError::blocks_queries`, #2861).
 *
 * Note: Glob patterns in `include` directives are not supported in multi-file mode
 * since there is no real filesystem to enumerate. Use explicit file paths instead.
 */
export function queryMultiFile(files: any, entry_point: string, query_str: string): any;

/**
 * Run a BQL query over a ledger whose files the HOST supplies.
 *
 * Same contract as [`validate_with_host`]; see it for the shape of `host`.
 *
 * # Errors
 *
 * When `host` is not an object carrying a callable `readFile`.
 */
export function queryWithHost(host: any, entry_point: string, query_str: string): any;

/**
 * Run a single named plugin against a Beancount source and return
 * the resulting directives as JSON.
 */
export function runPlugin(source: string, plugin_name: string): any;

/**
 * Validate multiple Beancount files with include resolution.
 *
 * Similar to `parseMultiFile`, but also runs validation.
 * Returns a `ValidationResult` indicating whether the ledger is valid.
 */
export function validateMultiFile(files: any, entry_point: string): any;

/**
 * Validate a Beancount source string.
 *
 * Parses, interpolates, and validates in one step.
 * Returns a `ValidationResult` indicating whether the ledger is valid.
 */
export function validateSource(source: string): any;

/**
 * Validate a ledger whose files the HOST supplies, one at a time.
 *
 * `host` is an object with:
 *
 * - `readFile(path) => string | null`: required. `null` means "no such
 *   file", which the loader reports as a missing include against the file
 *   that asked for it, and a query answers over. A throw means the same,
 *   unless the thrown error carries a `code` other than `ENOENT`, as Node's
 *   `fs` errors do (`EACCES`, `EISDIR`, ...): then the file exists but could
 *   not be read, which stops a query, as it stops `rledger query` (#2861). A
 *   host that can tell an unreadable file from a missing one should set
 *   `code` on what it throws.
 * - `glob(pattern) => string[]` — optional. Without it, a glob `include`
 *   reports "does not match any files", as a backend without glob support
 *   does.
 * - `realpath(path) => string` — optional, and the interesting one. The
 *   loader de-duplicates by the path this returns, so a host that resolves
 *   symlinks (and, on a case-insensitive filesystem, case) gets a file
 *   reached two ways loaded ONCE, without the caller having to know that
 *   include graphs can contain diamonds.
 *
 * # Why this exists alongside `validateMultiFile`
 *
 * `validateMultiFile` takes every file up front, which means the CALLER has
 * to know which files a ledger contains — so it walks `include` directives
 * itself. That is a second implementation of the loader's include handling,
 * and the MCP server's copy was wrong four separate ways before it was
 * replaced (#2100). Here the host supplies primitives that encode nothing
 * about beancount, and the walking has one implementation: this one, the
 * same `Loader` behind `rledger check` (#2101).
 *
 * # Errors
 *
 * When `host` is not an object carrying a callable `readFile`.
 */
export function validateWithHost(host: any, entry_point: string): any;

/**
 * Get version information.
 *
 * Returns the version string of the rustledger-wasm package.
 */
export function version(): string;

export type InitInput = RequestInfo | URL | Response | BufferSource | WebAssembly.Module;

export interface InitOutput {
    readonly memory: WebAssembly.Memory;
    readonly __wbg_ledger_free: (a: number, b: number) => void;
    readonly __wbg_parsedledger_free: (a: number, b: number) => void;
    readonly balances: (a: number, b: number, c: number) => void;
    readonly bqlCompletions: (a: number, b: number, c: number, d: number) => void;
    readonly expandPads: (a: number, b: number, c: number) => void;
    readonly format: (a: number, b: number, c: number) => void;
    readonly hashSources: (a: number, b: number, c: number) => void;
    readonly init: () => void;
    readonly ledger_balances: (a: number, b: number) => void;
    readonly ledger_directiveCount: (a: number) => number;
    readonly ledger_expandPads: (a: number, b: number) => void;
    readonly ledger_fromCache: (a: number, b: number, c: number) => void;
    readonly ledger_fromFiles: (a: number, b: any, c: number, d: number) => void;
    readonly ledger_getCompletions: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly ledger_getDirectives: (a: number, b: number) => void;
    readonly ledger_getErrors: (a: number, b: number) => void;
    readonly ledger_getOptions: (a: number, b: number) => void;
    readonly ledger_isValid: (a: number) => number;
    readonly ledger_query: (a: number, b: number, c: number, d: number) => void;
    readonly ledger_runPlugin: (a: number, b: number, c: number, d: number) => void;
    readonly ledger_serialize: (a: number, b: number) => void;
    readonly listPlugins: (a: number) => void;
    readonly parse: (a: number, b: number, c: number) => void;
    readonly parseMultiFile: (a: number, b: any, c: number, d: number) => void;
    readonly parsedledger_balances: (a: number, b: number) => void;
    readonly parsedledger_directiveCount: (a: number) => number;
    readonly parsedledger_expandPads: (a: number, b: number) => void;
    readonly parsedledger_format: (a: number, b: number) => void;
    readonly parsedledger_fromCache: (a: number, b: number, c: number, d: number, e: number) => void;
    readonly parsedledger_getCompletions: (a: number, b: number, c: number, d: number) => void;
    readonly parsedledger_getDefinition: (a: number, b: number, c: number, d: number) => void;
    readonly parsedledger_getDirectives: (a: number, b: number) => void;
    readonly parsedledger_getDocumentSymbols: (a: number, b: number) => void;
    readonly parsedledger_getErrors: (a: number, b: number) => void;
    readonly parsedledger_getHoverInfo: (a: number, b: number, c: number, d: number) => void;
    readonly parsedledger_getOptions: (a: number, b: number) => void;
    readonly parsedledger_getParseErrors: (a: number, b: number) => void;
    readonly parsedledger_getReferences: (a: number, b: number, c: number, d: number) => void;
    readonly parsedledger_getValidationErrors: (a: number, b: number) => void;
    readonly parsedledger_isValid: (a: number) => number;
    readonly parsedledger_new: (a: number, b: number) => number;
    readonly parsedledger_query: (a: number, b: number, c: number, d: number) => void;
    readonly parsedledger_runPlugin: (a: number, b: number, c: number, d: number) => void;
    readonly parsedledger_serialize: (a: number, b: number) => void;
    readonly query: (a: number, b: number, c: number, d: number, e: number) => void;
    readonly queryMultiFile: (a: number, b: any, c: number, d: number, e: number, f: number) => void;
    readonly queryWithHost: (a: number, b: any, c: number, d: number, e: number, f: number) => void;
    readonly runPlugin: (a: number, b: number, c: number, d: number, e: number) => void;
    readonly validateMultiFile: (a: number, b: any, c: number, d: number) => void;
    readonly validateSource: (a: number, b: number, c: number) => void;
    readonly validateWithHost: (a: number, b: any, c: number, d: number) => void;
    readonly version: (a: number) => void;
    readonly __wbindgen_export: (a: number, b: number) => number;
    readonly __wbindgen_export2: (a: number, b: number, c: number, d: number) => number;
    readonly __wbindgen_export3: (a: number, b: number, c: number) => void;
    readonly __wbindgen_export4: (a: number) => void;
    readonly __wbindgen_export5: () => number;
    readonly __wbindgen_externrefs: WebAssembly.Table;
    readonly __wbindgen_add_to_stack_pointer: (a: number) => number;
    readonly __wbindgen_export6: (a: number) => void;
    readonly __wbindgen_export7: (a: number, b: number) => void;
    readonly __wbindgen_start: () => void;
}

export type SyncInitInput = BufferSource | WebAssembly.Module;

/**
 * Instantiates the given `module`, which can either be bytes or
 * a precompiled `WebAssembly.Module`.
 *
 * @param {{ module: SyncInitInput }} module - Passing `SyncInitInput` directly is deprecated.
 *
 * @returns {InitOutput}
 */
export function initSync(module: { module: SyncInitInput } | SyncInitInput): InitOutput;

/**
 * If `module_or_path` is {RequestInfo} or {URL}, makes a request and
 * for everything else, calls `WebAssembly.instantiate` directly.
 *
 * @param {{ module_or_path: InitInput | Promise<InitInput> }} module_or_path - Passing `InitInput` directly is deprecated.
 *
 * @returns {Promise<InitOutput>}
 */
export default function __wbg_init (module_or_path?: { module_or_path: InitInput | Promise<InitInput> } | InitInput | Promise<InitInput>): Promise<InitOutput>;
