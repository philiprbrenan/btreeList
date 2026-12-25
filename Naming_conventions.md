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
- **`NC` suffix** means "no check": `getBitNC`/`setBitNC` skip the
  index validation the plain versions do in immediate mode. Callers
  use them where validity is already established.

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

## What to watch

The conventions are consistent, but three places punish a reader who
hasn't internalised them yet: case-only distinctions (`add`/`Add`,
`Merge.L`/`l`), `empty`/`full` on branches meaning body-only, and
`size` changing units with its qualifier. Everything else above is
compression that pays for itself once learned â which is why this
note exists instead of a rename.
