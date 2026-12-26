# Naming conventions in btreeList

The names in this code are compressed, but they are not arbitrary. Each
convention below carries information that a longer name would have to spell
out. Once you know the convention, the short name says *more*, not less,
because it says it everywhere consistently. This note is the key.

## Case is meaning

- **Lower-case arithmetic mutates, capitalised arithmetic copies.**
  `a.add(b)`, `a.inc()`, `a.up(3)` change `a` in place. `a.Add(b)`,
  `a.Inc()`, `a.Up(3)` duplicate `a` first and return the copy, leaving
  `a` untouched (`Program.java:1093` onwards). Same for bits:
  `flip/or/and` mutate, `Flip/Or/And` copy. Read the capital as
  "new value"; read the lower case as "in place".
- **Capitalised parameters, lower-case fields.** A parameter is named for
  what it is, capitalised: `insert(Int Key, Int Data)`, `free(Int Node)`.
  Fields are lower-case. So inside a method, `Key` is the argument that
  arrived and `key` is state the object already held. `Build Build` is
  the extreme case: the parameter is a `Build` and is called `Build`.
- **An `int` and its `Int` constant differ by case.** `maxSize` is the
  Java `int`; `MaxSize` is the same number as a program `Int` constant
  ready to use in generated code. Likewise `numberOfKeys` /
  `NumberOfKeys`, `logBitSize` / `LogBitSize`. Lower case = compile-time
  Java value, capital = value inside the program being generated.
- **Single capitals are roles in a pair.** In `Merge`, `L`/`R` are the
  left/right *slots* and `l`/`r` are the left/right *node indexes*.
  Capital = slot, lower case = node. (This one is worth knowing cold:
  confusing a slot with a node index is the classic bug here.)

## The space before the parameter list

A method definition has a space before its parameter list; a call does
not:

```java
private void mergeLeft (Branch Parent, Bint Pos, Merge Merge)   // definition
mergeLeft(p, d.slot, m);                                        // call
```

This is a search convention, and it pays off in an editor like Geany
where plain text search is the main navigation tool. Searching for
`mergeLeft (` â name, space, bracket â finds the definition and only
the definition. Searching for `mergeLeft(` finds the calls and only
the calls. No regular expression, no symbol index, no language server:
the distinction between "where is this defined" and "where is this
used" is carried in the text itself, so it works in Geany's find bar,
in `grep`, and in any tool that can search for a literal string. It
also makes rename-by-search-and-replace safe to scope: replace the
spaced form to change the definition, the unspaced form to change the
calls, and you can count each set before touching either.

The space does a second job visually. Definitions are laid out in
columns â return type, name, parameter list, then the comment far to
the right â and the space is what lets the parameter lists start in a
consistent column while the names vary in length. Scanning down a
file, the eye reads the name column and the parameter column
separately, which is how a file of several thousand lines stays
navigable without folding or an outline view.

Constructors of the generated-language statements follow the same
rule from the other side: `new If (cond)`, `new ForCount (n)` take the
space because they are declarations of generated code, not ordinary
calls â the space marks "a statement is being defined here".

## Vertical alignment

Code is laid out in columns, and the alignment is not decoration. It
is what makes similarity and difference visible at a glance.

Declarations align their types, names, initialisers and comments:

```java
  final Int N = new Int(new Int.Constant(), "count",             count());
  final Int M = new Int(new Int.Constant(), "midPoint",          N.Down());
  final Int R = new Int(new Int.Constant(), "right range start", M.Inc());
```

Read down any column and you read one aspect of every line: the names,
the labels, the values. A line that breaks the pattern breaks the
column, and the eye catches it without reading a word.

The same holds for whole routines. Symmetric routines â left and
right, even and odd, one and zero â are written with the same shape,
the same blank lines, the same comment column, so that laying one
against the other shows exactly where they differ and nowhere else.
That is how an asymmetry like a missing `free(q)` in one of four merge
routines, or an extra `putKeyValue` in one of two split routines,
stands out: the columns stop lining up. Conversely, when two routines
align perfectly except for the names of the things they act on, that
is the signal they are one routine written twice and can be collapsed
without changing the generated code.

Where a routine handles two mirror cases, alignment can go further:
give each step its own aligned pair of lines, one per direction,
rather than grouping all of one direction into a block and all of the
other into another:

```java
        if (Leaf.this == Left)  Left .copyMergeData(Right, MaxSize.Sub(rc), MaxSize);
        else                    Right.copyMergeData(Left,  Zero,            lc);

        if (Leaf.this == Left)  Left .slots.mergeFromRightEven(Right.slots);
        else                    Right.slots.mergeFromLeftEven( Left .slots);
```

Now the two directions are compared step by step, in adjacent lines,
with the differing arguments in the same columns. The reader never
has to hold one block in mind while reading the other, and a step
that exists in one direction but not the other has nowhere to hide.

Alignment therefore has to be maintained when code is edited, in a
fixed-width font, comments included. Reformatting that collapses the
columns â an auto-formatter, a proportional font, tabs rendered at a
different width â destroys information the layout was carrying, even
though the text is unchanged. The comment column far to the right is
part of this: comments form their own readable column, separate from
the code column, so either can be read down independently.

## The generated-program vocabulary

This code writes a program that runs in three modes â immediately in
Java, delayed as a recorded instruction stream, and as Verilog â so
names distinguish *which* world a value lives in.

- `Int`, `Bit`, `Bint` are values inside the generated program (a
  `Bint` is an `Int` that may be invalid, carrying a validity bit).
  Plain `int`/`boolean` are Java-side only.
- Inside `Int`/`Bit`: `i` is the current Java value, `v` is whether it
  is valid, `in`/`out` mark input wires and output registers, `top`
  means declared at the top level of the generated code.
- `ie` = emit an instruction, `ex` = execute it in Java, `ev` = emit
  the Verilog for it; prefix `b` for the boolean versions (`bie`,
  `bex`, `bev`). These six are the dispatch core of the whole system:
  every operation is defined once and routed to the three modes.
- `S`/`T`/`W` are the three phases every operation goes through:
  load source, load target, write back.
- `up`/`down` are shifts (`<<` / `>>>`), not increment/decrement â
  those are `inc`/`dec`. `add2` adds twice its argument.
- `If`/`Then`/`Else`, `For`, `ForCount`, `Until` are capitalised
  because they are statements of the generated language, written as
  anonymous subclasses so the same source produces Java execution, a
  recorded stream, or Verilog. `new If (cond) { void Then() {...}
  void Else() {...} }` is an if-statement in the generated program,
  not in Java. `IfServer`/`IfClient`/`IfLocal` branch on where the
  generated code is running.
- A method ending in `Remote` runs its body wherever the data lives
  (on the server holding that memory area in client/server mode).
  Collapsing `xRemote` into `x` is safe once remote-within-remote
  works, which is the TODO at the top of `Program.java`.
- `ok(...)` is an assertion that also becomes a check in the generated
  program. `say` prints, `err` reports and continues, `stop` is fatal.
- `z()` marks a line executed, `zz()` marks a subroutine executed;
  coverage analysis searches the source for these markers, so the
  names are deliberately tiny and sprinkleable.

## Builders

Every component (`Tree`, `Branch`, `Leaf`, `Slots`, `BitSet`,
`Program`) has a nested `Build` class holding its parameters, with
fluent setters named after the fields: `new Tree.Build().maxLeafSize(4)
.maxBranchSize(3).numberOfNodes(99)`. `build` (lower case) is the
stored copy of the parameters inside the built object. Two setters are
abbreviated: `cs(...)` sets client/server mode (in `Tree.Build` a
boolean, in `Program.Build` the number of servers), and
`immediate(...)` selects immediate execution.

## Tree vocabulary

- A **node** is a leaf or a branch; both occupy the same fixed-size
  memory slot, so either can replace the other. `at` is a node's index.
- **`top`** is a branch's rightmost child pointer â the child holding
  keys greater than every key in the branch body. "Top" means "above
  all the body keys", not physically highest.
- **`empty`/`full` on a branch refer to the body only.** An empty
  branch still has its `top` child â it has exactly one child. A full
  branch holds `maxBranchSize + 1` children counting `top`. On a leaf,
  empty/full mean what you'd expect: no keys / `maxLeafSize` keys.
- **`size` needs its qualifier.** `maxLeafSize`/`maxBranchSize` are
  entry counts. `leafSize`/`branchSize` are memory units. `nodeSize`
  is the larger of those rounded up to a power of two. `Build.size()`
  is total memory. In `BitSet`, `size()` is the requested size and
  `bitSize` is that rounded up to a power of two (the padding bits
  between them exist physically and start at zero).
- **`numberOfKeys` in `Slots` is the capacity**, the maximum keys the
  slots can hold; `count()` is how many there are now.
- **`data`** is the value stored under a key in a leaf; in a branch,
  the "data" associated with a slot is the child node index. Same
  mechanism, different payload.
- **`key`** in `Slots` can be a key value or an index into the key
  array; parameter names distinguish them (`Key` the value,
  `KeyIndex`/`Index` the position). `usedSlotsToKeys` maps slot
  positions to key-array indexes; `usedKeysToSlots` is its inverse.
  The indirection is what lets keys stay unordered in storage while
  slots present them in order.
- **`usedChain`** is the allocation map: bit set = node in use.
  Comments sometimes call it the free chain (allocation takes the
  first zero bit). `usedChainCount()` counts allocated nodes.
- **`sk`** is the splitting key â the key promoted to the parent when
  a node splits, equal to the maximum key of the left half.
  **`eqKey`** records that a search found a branch slot whose key
  equals the search key. **`BOL`** is branch-or-leaf.
  **`mnl()`** is the maximum number of levels, used as the loop bound
  that stops a descent running away; `mnl2()` is twice it, for path
  storage.
- **`mergeLeft`/`mergeRight`** (and `â¦LeftLeft`/`â¦RightRight`) do not
  merge; they *find* a merge candidate pair and record it in a
  `Merge`. The merge itself is `mergeLeftIntoRightSibling` and kin.
  `Branch.mergeRight(Right, Sk)` merges the right branch into this
  one, so the result stays on the left â the name names the source,
  whereas `splitRight` names the destination.
- **`squashRoot`** promotes the root's top child into the root and
  frees the child, reducing the height by one.
- **`pos*` fields** are offsets in a memory layout (`posNodes`,
  `posUsedChain`, `posCount`, `posHeight`); **`ref*` fields** are
  `Memory.Ref` handles to regions of that layout. `unitsNeededFor*`
  sizes each region.
- **Key prefix storage** (patch prepared 2026-12-26 against main
  `3232dc9`, awaiting application): `keyMaxSize` is the length of a
  logical key in Java integers â the Java `int` field in `Tree`,
  `Node.Build` and `Slots`, with `KeyMaxSize` the same number as a
  program `Int` constant in `Slots`, following the case convention
  above. Lower bound and default are both 1. At the end of the slots
  memory sit `slotsPrefixSize`, the current length of the prefix
  common to every key in the node, and `slotsKeyPrefix[keyMaxSize]`,
  the prefix itself, reached through `posSlotsPrefixSize` /
  `posSlotsKeyPrefix` and `refSlotsPrefixSize` / `refSlotsKeyPrefix`.
  `currentLogicalKeyLength()` is derived, never stored:
  `keyMaxSize - slotsPrefixSize` slot-key integers per logical key,
  held as contiguous blocks (pairs at 2, triples at 3). Storing
  `slotsPrefixSize` is what makes clearing initialise correctly â
  cleared to 0, it gives `currentLogicalKeyLength = keyMaxSize`,
  whole keys with no prefix yet. `numberOfKeys` counts slot-key
  integer positions, so capacity is
  `numberOfKeys / currentLogicalKeyLength` logical keys (one entry at
  zero length, the whole key in the prefix), and `numberOfKeys` must
  be at least `keyMaxSize`. After a split the prefix lengthens while
  the first integer of every block agrees: that integer moves into
  `slotsKeyPrefix`, the blocks compact to the new smaller length, and
  the slots-to-keys indexes are adjusted to the new block starts.
- **`NC` suffix** means "no check": `getBitNC`/`setBitNC` skip the
  index validation the plain versions do in immediate mode. Callers
  use them where validity is already established.

- **Node**: `Leaf` and `Branch` extend `Node`, which holds their common
  construction and layout (`Node.Build`, `MemoryPositions`), the common
  fields (`maxSize`, `refNode`, `refData`, `MaxSize`), and the remote
  `empty`/`full`/`count` wrappers, whose labels are rebuilt from the node
  `name`/`kind` (`Leaf`/`leaf`, `Branch`/`branch`). `Leaf.Build` and
  `Branch.Build` extend `Node.Build` and override the fluent setters so
  chains keep their subtype; `Branch.Build.MemoryPositions` adds
  `posTop`/`posLevel`, reached through `branchMemoryPositions`. Split,
  merge, insert, compact, clear, print and the remote-versus-direct
  `data(Int)` asymmetry stay in the subclasses, `data(Int)` and `print()`
  being the two abstract hooks. The fluent setters look identical in
  `Node.Build` and `Leaf.Build` (`Build immediate (boolean Immediate)`)
  but `Build` resolves to the innermost enclosing class, so one returns
  `Node.Build` and the other `Leaf.Build`. Java allows this because an
  overriding method may narrow its return type to a subtype â a covariant
  return type â and `Leaf.Build` extends `Node.Build`. That is what keeps
  a chain such as `new Leaf.Build().maxSize(8).immediate(false)` typed as
  `Leaf.Build` for the `Leaf` constructor.
- **A node is its slots** (patch prepared 2026-12-26 against main
  `87225bb`, awaiting application): `Node extends Slots`, because the
  relationship is one to one â there is no node without its slots and no
  slots in a node apart from the node. There is no `slots` field and no
  delegation layer: `firstSlot`, `nextSlot`, `compactSlotsLeft`,
  `splitRightEven`, `mergeFromRightEven`, `new Find(Key)` and the rest are
  inherited. `Node.Build` does not extend `Slots.Build`; the `Node`
  constructor translates its parameters into a fresh `Slots.Build` â
  `numberOfKeys` is `maxSize`, `offset` steps the slots over the mark at
  `posMark`, `memory` is the whole node or its size to allocate, and
  `atName` (`Leaf at` / `Branch at`) makes the slots copy the supplied
  location into a variable of their own, as the node did before. Two
  memory references therefore coexist and must not be confused:
  `refNode` is the whole node (mark, slots, data, top, level) and the
  inherited `mainMemoryRef` is the slots alone. `bytesNeeded()` is the
  node size, inherited `size()` the slots size; `copy(Node)` copies the
  whole node, inherited `copy(Slots)` the slots alone. Inheritance forces
  two renames so that overrides do not change meaning: slot deletion is
  `deleteSlot`/`deleteSlotAndKey` in `Slots`, leaving `delete(Key)` to the
  leaf and branch, and the branch's remote wrapper is `deleteSlotRemote`,
  leaving `deleteSlot` direct for the split routines that call it already
  remote. Likewise `Slots` internals call `emptySlots`/`fullSlots`/
  `countSlots`, so the `Node` overrides of `empty`/`full`/`count` â remote,
  labelled for the leaf or branch, `full` in particular being remote where
  the slots version is direct â are not picked up inside slot operations.
  `slotsCode()` is final and empty in `Node`: the `Slots` constructor calls
  it before the node fields are set, so `leafCode()`/`branchCode()`, called
  after construction, remain the test hooks. Relocating slots for
  redistribution now uses a fresh `Slots.Build` rather than overwriting the
  source build, which may be a node's build reused by `Tree`.

## Test and file-name vocabulary

- `f(...)` is `String.format`, `s(...)` substitutes key/value pairs
  into a string, `q(...)` quotes. `ifs` is int-from-string, `lui` is
  long-unsigned-int.
- File names: `fe` joins components with an extension, `fn` joins
  without, `fp` makes a path; the capitalised `fE/fN/fP` prepend a
  leading name. `fex`/`fnx` strip or take the extension, `fpx` takes
  the folder, `fqn` the absolute path. In `FileNames`, a `$` suffix
  means "with folder": `c$()` is the full path, `c()` the bare name.
- `runTest=N` selects test N; each file's tests are numbered from 1
  and the workflow matrix runs them all.

## Java subtleties in this area

- **Fields do not override; they hide.** `Branch.Build.memoryPositions`
  hides `Node.Build.memoryPositions`, so both fields exist in one
  object and which one a read sees depends on the declared type of
  the expression. That is why `Branch.Build.build()` must sync the
  two. Methods dispatch on the object's real class; fields and static
  methods are resolved from the declared type.
- **Overload choice is compile-time, override dispatch is run-time.**
  `data(Int)` and `data(int)` are overloads chosen from the argument
  types as written; `Leaf.data(Int)` overriding `Node.data(Int)` is
  chosen from the object's class. Widening a parameter in a subclass
  creates an overload, not an override, and calls through the
  superclass type will not reach it. `@Override` turns that silent
  mistake into a compile error.
- **An override may widen access and narrow `throws`, never the
  reverse.** A `private` superclass method is not inherited at all, so
  a same-named subclass method is a new method, not an override.
- **Constructors run superclass-first, and virtual dispatch is live
  throughout.** If a superclass constructor calls an overridable
  method, the subclass override runs before subclass fields are
  initialised. `leafCode()`/`branchCode()` are called at the end of
  the subclass constructors for this reason.
- **Inner classes carry their enclosing instance.** `MemoryPositions`
  is a non-static inner class of `Build`, so it can read `slots` and
  `dataUnits()` from its `Build`; `Build` itself is `static`, so it
  carries no enclosing `Leaf`/`Branch`/`Node`. An anonymous class such
  as `new If (...) {void Then() {...}}` likewise captures its
  enclosing instance, which is why `this` inside it is the `If` and
  `Leaf.this` is needed for the leaf.
- **Arrays are covariant, generics are invariant.** `Leaf[]` is a
  subtype of `Node[]`, which is unsound and checked at run time with
  `ArrayStoreException`; `List<Leaf>` is not a subtype of
  `List<Node>`, and wildcards (`? extends`, `? super`) are how
  variance is expressed there â producer extends, consumer super.
- **Erasure.** Generic type arguments do not exist at run time, so
  overloads differing only in type arguments clash, and `instanceof`
  cannot test them. Bridge methods, as with the covariant setters,
  are the compiler papering over the gap between source types and
  erased bytecode signatures.

## What to watch

The conventions are consistent, but three places punish a reader who
hasn't internalised them yet: case-only distinctions (`add`/`Add`,
`Merge.L`/`l`), `empty`/`full` on branches meaning body-only, and
`size` changing units with its qualifier. Everything else above is
compression that pays for itself once learned â which is why this
note exists instead of a rename.
