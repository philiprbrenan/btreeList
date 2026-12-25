# Long keys for btreeList â fixed-length keys, bits only

*Prepared 25 December 2026; simplified the same evening by philip's decision below.
The long keys that matter are structured, concatenated keys â the equivalent of SQL
composite keys combining simple keys from several base tables â so that one tree can
serve information dependent on multiple tables, rather than many individual trees.
Long URLs are a side benefit; SHA-256 hashing those would probably be acceptable.*

## The decision

**Skip variable-length keys.** They add a great deal of complication while buying
very little, given that SHA-256 hashing does most of the work for genuinely
variable-length material. So:

- Every key is **fixed length**, and is considered simply as **bits**.
- If the bits have any internal structure, that is a problem for some higher-level
  piece of software. The chip itself has no interest in the validity or otherwise
  of the bits.
- The chip's sole goal is to transform long keys into shorter pieces of data which,
  with multiple lookups, can be used to construct more keys.

That removes, at a stroke, everything the earlier draft of this note was wrestling
with: no order-preserving encoding scheme, no string terminators or escaping, no
null tags, no descending-component complements, no collation, no component
vocabulary to choose. Comparison in the tree is comparison of fixed-length bit
strings, which is what the hardware already wants to do.

## What the higher level does instead

Structure lives above the chip, where it can change without new silicon:

- A structured key is laid out by the higher level as fixed-width fields
  concatenated into the fixed-length key. If the fields are laid out most
  significant first, bit-string order is tuple order, and a prefix of the key is a
  coarser key â `(tenant, table)` prefix-scans one table, `(tenant, table, row)`
  is a point lookup â all in the one tree. The chip neither knows nor cares that
  this is what the bits mean.
- Anything variable-length or unstructured â a URL, a long string, a blob â is
  reduced by the higher level before it reaches the chip, typically by SHA-256 to
  a fixed 32 bytes, which then sits in the key as just another fixed-width field.
  Equality is preserved; prefix order for such material is given up, which is
  acceptable precisely because nobody range-scans URLs.
- Signedness, dates, floating point, nulls, descending order: all higher-level
  layout choices (flip a sign bit, complement a field, reserve a tag value),
  made once in software, invisible to the chip.

## Long keys into shorter pieces, multiple lookups

The chip's part of the bargain is the transformation: a long key goes in, shorter
pieces of data come out, and those pieces â through multiple lookups â construct
further keys. So a key too long for one fixed-length slot is not stored whole and
is not rejected; it is decomposed, each piece is looked up in turn, and the result
of one lookup forms or extends the key for the next. The tree only ever sees
fixed-length bit strings; length is handled by iteration, not by variable-length
machinery in the node.

This keeps the node format, the comparison, the split/merge arithmetic and the
Verilog exactly as simple as they are now, however long the logical keys become.
The cost is paid in number of lookups, which is visible, measurable and under the
higher level's control, rather than in hardware complexity, which is none of those.

## Per-node common prefix: eight configurations

Customers construct long fixed keys encoding the equivalent of
`datacenter/zone/database/schema/table/key1/key2/...`, so many keys share a long
common prefix â every key in one table shares everything up to the table name.
Storing that prefix in every key in every node wastes the node. Instead:

- **Each node stores one common prefix**, shared by every key in the node. What is
  stored per key is only the suffix after the prefix. The full key is prefix +
  suffix, reconstructed whenever it is needed.
- **Routing against a node is one comparison.** If a supplied key is less than the
  prefix extended by zeros (bit comparison), it is less than every key in the node;
  if greater than the prefix extended by ones, it is greater than every key in the
  node. Only a key that actually carries the prefix needs to be compared against
  the suffixes inside.
- **Comparisons inside the node never re-compare the prefix.** Knowing the prefix
  length, equals and less-than operations compare suffixes only. The shared part
  is compared once, on arrival, not once per key examined.
- **Only a fixed number of prefix lengths are allowed**, perhaps in powers of two,
  to avoid making things overly complex. Say **8 configurations**, and each node
  is operated independently in one of them: a 3-bit configuration field in the node
  header says how long its prefix is, and therefore how long its stored suffixes
  are and how many keys fit.

The configurations line up with depth in the tree, automatically:

- **Top-level nodes**: short prefix, so stored keys are long and only a few fit in
  the node. That is ideal for the root, as it reduces contention there.
- **Deeper nodes**: clustering means the keys in a node genuinely share a longer
  prefix, so the prefix stored is longer, the suffixes are shorter, and ever more
  keys fit per node as you go down.

No policy has to enforce this gradient. It falls out of the keys themselves: a
node's usable prefix is the common prefix of the keys routed to it, and that
lengthens with depth because routing narrows the range. The node's configuration
is chosen from the allowed lengths at or below its actual common prefix.

### Consequences to work through

- **Split**: each child inherits at least the parent's prefix and will usually be
  able to extend it, since its keys occupy half the range. Choosing the child's
  configuration is computing the common prefix of its keys â equivalently, of its
  smallest and largest key, since every key between them shares that prefix â and
  rounding down to an allowed length.
- **Merge and redistribute**: the combined range is wider, so the common prefix
  can only stay the same or shorten; the configuration may have to step down to a
  shorter prefix and longer suffixes, which is exactly the direction that reduces
  how many keys fit. Merge feasibility therefore depends on configuration as well
  as count.
- **Insert**: a key routed to a node lies between the node's smallest and largest
  keys, so it necessarily carries the node's common prefix; insertion never
  invalidates the prefix. It can only fail to fit by count, which is the existing
  split path.
- **Validation**: a node is well formed if every stored suffix, prefixed, lies in
  the node's range, the prefix is a prefix of every full key, and the
  configuration's prefix length does not exceed the keys' actual common prefix.
  All checkable by the invariant validator.
- **Branch nodes** get the same treatment as leaves: separator keys share prefixes
  for the same reason, and the prefix-extended-by-zeros/ones test is the routing
  decision.

## What remains to decide

1. **Fixed key length**: how many bits, and is it a build parameter like leaf and
   branch sizes, so the trade-off against node occupancy can be measured?
2. **The eight configurations**: the allowed prefix lengths â powers of two in
   absolute bits, which keeps the hardware simplest if the key length is fixed at
   build time, or fractions of the fixed key length, which make the configurations
   mean the same thing whatever key length a customer builds for. And how many
   keys each configuration holds in a node of a given size.
3. **Piece size and decomposition**: how a long key is cut into pieces, and what a
   lookup returns that lets the next key be constructed.
4. **Hash width**: SHA-256 at 32 bytes as the standard reduction for
   variable-length material, or a shorter truncation where collision risk allows.

## Why this is also the investor story

Vladislav Rogozin's questions â how much of the round is available, and whether
prospective customers have agreed to evaluate the prototype â will be answered by
people asking what the hardware does that a forest of software trees does not.
"One tree, structured keys, prefix scans, in hardware" is a sentence a customer can
evaluate, and the fixed-length-bits decision makes it a simpler sentence to defend:
the chip does one thing, fixed-length bit-string keys, and everything else is
software above it. The per-node common prefix is what makes that one thing
efficient for the keys customers actually construct, where everything up to the
table name is shared.
