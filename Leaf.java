//----------------------------------------------------------------------------------------------------------------------
// Leaf of a B-tree implemented using distributed sparse slots.
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
// Compact left and right should be done in parallel
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;

class Leaf extends Program implements Program.Locatable                                                                 // A leaf in a B-tree that translates keys into values to be implemented as an application specific integrated circuit
 {final int         maxSize;                                                                                            // The maximum number of entries in a leaf of the tree
  final Slots         slots;                                                                                            // Slots used to order keys in leaf
  Memory.Ref  mainMemoryRef = null;                                                                                     // Byte memory reference containing the tree
  final Int              at = new Int("Leaf at");                                                                       // Node containing leaf in memory
  final Memory.Ref refSlots;                                                                                            // The slot associated with each key being used
  final Memory.Ref refData;                                                                                             // Bitset showing which slots are being mapped to keys
  final Build        build;                                                                                             // Build used to construct this leaf
  final Int        MaxSize;                                                                                             // Constant maximum size of leaf

//D1 Construction                                                                                                       // Construct and layout a leaf

  final static class Build                                                                                              // Parameters describing a leaf
   {Integer                 maxSize;                                                                                    // Maximum number of keys in leaf
    Int                          at;                                                                                    // The location of the leaf
    boolean               immediate = true;                                                                             // Immediate execution mode
    Program                  parent;                                                                                    // Parent program if any
    Memory.Ref        mainMemoryRef;                                                                                    // Program memory to be used
    MemoryPositions memoryPositions;                                                                                    // Layout of memory
    Slots.Build               slots;                                                                                    // Bytes needed for slots

    Build immediate (boolean Immediate ) {immediate     = Immediate; return this;}
    Build   maxSize (int     MaxSize   ) {maxSize       = MaxSize;   return this;}
    Build    memory (Memory.Ref Ref    ) {mainMemoryRef = Ref;       return this;}
    Build    parent (Program Parent    ) {parent        = Parent;    return this;}
    Build        at (Int     At        ) {at            = At;        return this;}

    Program.Build build ()                                                                                              // Create a description of the needed containing program
     {final Program.Build p = new Program.Build();                                                                      // Description of containing program
      final Slots.Build   s = slots = new Slots.Build().numberOfKeys(maxSize);
      final Program.Build S = s.build();                                                                                // Has the side effect of computing the size of the slots
      memoryPositions       = new MemoryPositions();
      if (mainMemoryRef == null) p.memory(size());                                                                      // Allocate memory for testing if no main  memory has been supplied
      if (parent        != null) p.parent(parent);
      p.immediate(immediate);
      return p;
     }

    final class MemoryPositions                                                                                         // Layout of memory
     {final int posMark  = 0;                                                                                           // A tree consists of nodes: leaves and branches. This field tells us which one we have
      final int posSlots = posMark  + 1;
      final int posData  = posSlots + slots.size();
      final int size     = posData  + dataUnits();
     }

    int      size () {return memoryPositions.size;}                                                                     // Units needed for the slots
    int dataUnits () {return maxSize;}                                                                                  // Units needed for the data
   }

  Leaf(Build Build)                                                                                                     // Create a description of a leaf
   {super(Build.build());                                                                                               // Program for leaf
    build         = Build;
    maxSize       = Build.maxSize;
    if (maxSize % 2 == 1) stop("MaxSize should be even not odd:", maxSize);                                             // Not strictly true but slightly easier to cope with
    if (maxSize < 2)      stop("MaxSize must be at least 2:",     maxSize);
    final Build.MemoryPositions m = build.memoryPositions;
    mainMemoryRef = Build.mainMemoryRef != null ? Build.mainMemoryRef : mainMemory.new Ref();                           // Either a reference to some memory has been supplied or create a reference to some locally allocated memory to contain the bitset
    refSlots      = mainMemoryRef.step(m.posSlots);                                                                     // Slots provide an order to order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refData       = mainMemoryRef.step(m.posData);                                                                      // Slots in use
    if (build.at != null) at.set(build.at);                                                                             // The location of the leaf, if supplied
    slots         = new Slots(new Slots.Build().numberOfKeys(maxSize).memory(refSlots).parent(program()).at(at));       // Slots for leaf
    MaxSize       = new Int("maximum size of leaf:", maxSize());                                                        // Constant maximum size of leaf
    leafCode();                                                                                                         // Generate machine code if any assembler code has been supplied
   }

  protected void leafCode () {}                                                                                         // Override this method to provide code for testing the leaf

  void   lockLeaf () {program().getLock(at);}                                                                           // Lock a leaf
  void unlockLeaf () {program().freeLock(at);}                                                                          // Unlock a leaf

  public Int  getLocation () {return at;}                                                                               // The location of this node in memory

  Bit               empty ()                     {return slots.empty();}                                                // Is the leaf empty
  Bit                full ()                     {return slots.full ();}                                                // Is the leaf full
  Int               count ()                     {return slots.count();}                                                // Number of key/data pairs in the leaf
  int             maxSize ()                     {return maxSize;}                                                      // Number of key/data pairs in the leaf
  private Int        data (Int Index)            {return refData.getInt(Index);}                                        // Get data at a direct index
  private Int    slotData (Int Index)            {return data(keyIndex( Index));}                                       // Get data at a slot index
  private int        data (int Index)            {return refData.getInt(Index);}                                        // Get data at an index
  private void       data (Int Index, Int Value) {refData.putInt(Index, Value);}                                        // Set the data at the index specified directly
  private void   slotData (Int Index, Int Value) {refData.putInt(keyIndex(Index), Value);}                              // Set the data at the index specified by slot
  private int bytesNeeded ()                     {return build.size();}                                                 // Number of bytes needed to contain a leaf
  void              clear ()                     {mainMemoryRef.clear(bytesNeeded());}                                  // Clear memory associated with the leaf
  void               copy (Leaf Source)          {mainMemoryRef.copy(Source.mainMemoryRef, bytesNeeded());}             // Copy one leaf into another leaf

  private Bint  firstSlot ()                     {return slots.firstSlot();}                                            // First occupied slot
  private Bint   nextSlot (Int Pos)              {return slots.nextSlot(Pos);}                                          // Next occupied slot after the given slot
  private Bint   prevSlot (Int Pos)              {return slots.prevSlot(Pos);}                                          // Previous occupied slot before the given slot
  private Bint   lastSlot ()                     {return slots.lastSlot();}                                             // Last occupied slot

  Bint            lastKey ()                                                                                            // Last key in leaf if there is one
   {final Bint i = lastSlot();                                                                                          // Index of slot referencing last key
    new If (i) {void Then() {i.set(keyValue(i.i()));}};                                                                 // Last key in leaf if there is one
    return i;
   }

  Bint      lastKeyRemote ()                                                                                            // Last key in leaf if there is one
   {final Bint l = new Bint("Last key");                                                                                // Index of slot referencing last key
    new RemoteExecution(at, computables(mainMemoryRef), l)
     {void remoteExecutionBody()
       {final Bint i = lastSlot();                                                                                      // Index of slot referencing last key
        new If (i) {void Then() {l.copy(lastKey());}};
       }
     };
    return l;
   }

  Bit emptyRemote ()                                                                                                    // Is a remote leaf empty
   {final Bit e = new Bit("empty leaf");

    new RemoteExecution(at, computables(refSlots.base), e)
     {void remoteExecutionBody()
       {e.set(empty());
       }
     };
    return e;
   }

  Bit fullRemote ()                                                                                                     // Is a remote leaf empty
   {final Bit e = new Bit("full leaf");

    new RemoteExecution(at, computables(refSlots.base), e)
     {void remoteExecutionBody()
       {e.set(full());
       }
     };
    return e;
   }

  Int countRemote ()                                                                                                    // Count of key value pairs in a remote leaf
   {final Int c = new Int("count key/value pairs in leaf");
    new RemoteExecution(at, computables(refSlots.base), c)
     {void remoteExecutionBody()
       {c.set(slots.count());
       }
     };
    return c;
   }

  private Slots.FindGe findGe(Int Key)   {return slots.new FindGe(Key);}                                                // Find slot containing the first key greater than or equal to the search key

  class FirstEntry                                                                                                      // Details of first entry in this leaf
   {final Bint slot;                                                                                                    // Index of first slot
    final Int   key = new Int("Key");                                                                                   // Key associated with first slot if there is one
    final Int  data = new Int("Data");                                                                                  // Data associated with first key

    FirstEntry()
     {slot = firstSlot();                                                                                               // First used slot is the first entry
      new If (slot)
       {void Then()
         {final Int f = slot.i();                                                                                       // Index of first slot
          key .set(keyValue(f));                                                                                        // Key from first slot
          data.set(slotData(f));                                                                                        // Data associated with key
         }
       };
     }
   }

  class LastEntry                                                                                                       // Details of last entry in this leaf
   {final Bint slot;                                                                                                    // Index of last slot
    final Int   key = new Int("Key");                                                                                   // Key associated with last slot if there is one
    final Int  data = new Int("Data");                                                                                  // Data associated with first key

    LastEntry()
     {slot = lastSlot();                                                                                                // Last used slot is the last entry
      new If (slot)
       {void Then()
         {final Int l = slot.i();                                                                                       // Index of last slot
          key .set(keyValue(l));                                                                                        // Key from last slot
          data.set(slotData(l));                                                                                        // Data associated with key
         }
       };
     }
   }

//D1 Delete, find, insert                                                                                               // Delete, find, insert keys and data in a leaf

  public Bint              find (Int Key)   {return getDataFromKey(Key, false);}                                        // Get the data associated with a key
  public Bint            delete (Int Key)   {return getDataFromKey(Key, true);}                                         // Get the data associated with a key and delete the key if it exists.  At this point we do not clean up the value corresponding to the key because the determination of whether the value is valid or not is done solely in the slots and, as there is no preferred value to set into the values array to mark it as not in use, it is sufficient to leave the existing value there.
  private void       deleteSlot (Int Slot)  {slots.delete(Slot);}                                                       // Delete a slot in the leaf given the index of the slot
  private void deleteSlotAndKey (Int Slot)  {slots.delSlotAndKey(Slot);}                                                // Delete the slot and its associated key
  private Int          keyIndex (Int Index) {return slots.getSlotToKeyIndex(Index);}                                    // The index of the key from the index of the slot in the leaf
  private Int          keyValue (Int Index) {return slots.getSlotToKeyValue(Index);}                                    // The value of the key from the index of the slot in the leaf

  public class FindLeafKey                                                                                              // Find a key within a leaf
   {final Int   key = new Int( "key");                                                                                  // Search key
    final Bint slot = new Bint("slot");                                                                                 // Slot that indexes key if found
    final Int  data = new Int( "data");                                                                                 // Data associated with found key

    FindLeafKey (Int Key)
     {key.set(Key);                                                                                                     // Record the search key
      new RemoteExecution(at, computables(refSlots.base, key),  slot, data)
       {void remoteExecutionBody()
         {final Slots.Find f = slots.new Find(key);                                                                     // Locate the specified key in the leaf
          new If (f.equal)                                                                                              // Found a matching key
           {void Then()                                                                                                 // Key exists in leaf
             {slot.set(f.slot.i());                                                                                     // Record indexing slot to show that the key was found
              final Int ki = keyIndex(f.slot.i());
              final Int di = data(ki);
              data.set(data(keyIndex(f.slot.i())));                                                                     // Data associated with key
             }
            void Else()                                                                                                 // Key does not exist in the leaf
             {data.set(0);                                                                                              // There is no data because the key was not found, but we set data to zero to avoid having to transfer the validity of each bit and integer across the network
             }
           };
         }
       };
     }
    void deleteKey ()                                                                                                   // Delete the key assuming that it exists
     {new RemoteExecution(at, computables(refSlots.base, slot.i()))
      {void remoteExecutionBody()
        {deleteSlot(slot.i());
        }
      };
     }
    void   setData (Int Data) {slotData(slot.i(), Data);}                                                               // Delete the key assuming that it exists
   }

  public class FindLeafKeyGe                                                                                            // Find the first key within a leaf greater than or equal to the specified search key
   {final Int   key = new Int( "key");                                                                                  // Search key
    final Bint slot = new Bint("slot");                                                                                 // Slot that indexes key if found
    final Int  data = new Int( "data");                                                                                 // Data associated with found key

    FindLeafKeyGe(Int Key)
     {key.set(Key);                                                                                                     // Record the search key
      final Slots.FindGe n = findGe(Key);                                                                               // Search
      new If (n.slot)
       {void Then()
         {final Int s = n.slot.i();                                                                                     // Slot referencing the next key
          key .set(keyValue(s));                                                                                        // Key from last slot
          data.set(slotData(s));                                                                                        // Data associated with key
         }
        void Else() {unlockLeaf();}                                                                                     // Free the lock on the leaf as no next key was found
       };
     }
   }

  private Bint getDataFromKey (Int Key, boolean Delete)                                                                 // Get the data associated with a key with the option of deleting the key if found
   {final Slots.Find f = slots.new Find(Key);                                                                           // Find the key
    final Bint       r = new Bint();                                                                                    // Result
    new If (f.equal)                                                                                                    // Found the key
     {void Then()
       {r.set(data(keyIndex(f.slot.i())));                                                                              // Get data associated with key
        if (Delete) deleteSlot(f.slot.i());                                                                             // Delete the key if requested
       }
     };
    return r;                                                                                                           // Return data associated with key
   }

  void insert (Int Key, Int Data)                                                                                       // Insert a key, data pair into a leaf returning the index of the containing slot
   {if (immediate() && slots.new Find(Key).equal.b()) stop("Key already exists in leaf:", Key, print());                // The key must not already be present
    final Slots.Insert i = slots.insertRemote(Key);                                                                     // Insert key
    new RemoteExecution(new Int(at), computables(Data, i.key, i.slot, i.inserted, mainMemoryRef))
     {void remoteExecutionBody()
       {final Int k = new Int(new Int.Constant(), "insert key", keyIndex(i.slot.i()));                                  // Key into which the insertion was performed
        data(k, Data);
       }
     };
   }

//D1 Compact, Split, Merge                                                                                              // Compact, split or merge leaves
//D2 Compact                                                                                                            // Compact a leaf to the left or right

  private void compactLeft ()                                                                                           // Compact a leaf to the left
   {final Slots.CompactData sd = slots.new CompactData() {void update() {data(target, data(source));}};                 // Compact data to match
    new RemoteExecution(at, computables(refSlots.base))
     {void remoteExecutionBody()
       {slots.compactSlotsLeft();                                                                                       // Compact the slots to match
        slots.compactKeysLeft(sd);                                                                                      // Compact the slots to match
       }
     };
   }

  private void compactRight ()                                                                                          // Compact a leaf to the right
   {final Slots.CompactData sd = slots.new CompactData() {void update() {data(target, data(source));}};                 // Compact data to match
    new RemoteExecution(at, computables(refSlots.base))
     {void remoteExecutionBody()
       {slots.compactSlotsRight();                                                                                      // Compact the slots to match
        slots.compactKeysRight(sd);                                                                                     // Compact the slots to match
       }
     };
   }

//D2 Split                                                                                                              // Split a full leaf into two leaves

  Int splitRight (Leaf Right)                                                                                           // Split a full leaf rightwards into a supplied leaf and return the splitting key value
   {if (immediate() && count().i() < 2) stop("Leaf too small to be split");                                             // The leaf must be large enough to split
    final Leaf left = this;                                                                                             // Current leaf is on the left
    Right.refData.copy(left.refData, build.dataUnits());                                                                // Copy data - the positions of the keys is not changed by a split so the original key,data positions are still in effect after the copy
    return new Int(new Int.Constant(), "split", left.slots.splitRightEven(Right.slots));                                // Split the slots
   }

  Int splitLeft (Leaf Left)                                                                                             // Split a full leaf leftwards into a supplied leaf and return the splitting key value
   {if (immediate() && count().i() < 2) stop("Leaf too small to be split");                                             // The leaf must be full
    final Leaf right = this;                                                                                            // Current leaf is on the right
    Left.refData.copy(right.refData, build.dataUnits());                                                                // Copy data - the positions of the keys is not changed by a split so the original key,data positions are still in effect after the copy
    return new Int(new Int.Constant(), "split", right.slots.splitLeftEven(Left.slots));                                 // Split the slots
   }

//D2 Merge                                                                                                              // Merge two leaves

  private Int mergeLimit () {return MaxSize;}                                                                           // Combined leaf size limit for a merge

  private void copyMergeData (Leaf Source, Int Start, Int End)                                                          // Copy the data values directly in the specified key range from the specified source and place them in the exact same position in the target
   {new ForCount (Start, End)
     {void body(Int Index)
       {final Int s = new Int("Source data");                                                                           // The keys have been compacted left and right so we can copy them from the source position into the same position in the target without collisions
        new RemoteExecution(Source.at, computables(Index, Source.mainMemoryRef), s)
         {void remoteExecutionBody()
           {s.set(Source.data(Index));                                                                                  // The keys have been compacted left and right so we can copy them from the source position into the same position in the target without collisions
           }
         };
        new RemoteExecution(at, computables(s, Index, mainMemoryRef))
         {void remoteExecutionBody()
           {data(Index, s);                                                                                             // The keys have been compacted left and right so we can copy them from the source position into the same position in the target without collisions
           }
         };
       }
     };
   }

  Bit mergeRight (Leaf Right)                                                                                           // Merge the specified leaf into the right of this leaf
   {final Leaf left = this;
    final Int    lc = new Int(new Int.Constant(), "left count",  left .count());
    final Int    rc = new Int(new Int.Constant(), "right count", Right.count());
    final Bit     r = new Bit().clear();

    new If (lc.Add(rc).le(mergeLimit()))
     {void Then()
       {r.set();
        left .compactLeft();    Right.compactRight();                                                                   // Compact so both the slots and keys are in opposing extremal positions to avoid collisions when we merge
        final Slots.CompactData ld = slots.new CompactData() {void update() {left .data(target, left .data(source));}}; // Compact data to match
        final Slots.CompactData Rd = slots.new CompactData() {void update() {Right.data(target, Right.data(source));}}; // Compact data to match
        left .slots.compactKeysLeft (ld);
        Right.slots.compactKeysRight(Rd);

        left.copyMergeData(Right, MaxSize.Sub(rc), MaxSize);                                                            // Copy the right data values into the left data values
        left.slots.mergeFromRightEven(Right.slots);                                                                     // Merge the slots
       }
     };
    return new Bit(new Bit.Constant(), "r", r);                                                                         // Make a constant bit out of a mutable one which adds safety at the cost of more bits.  Possibly remove constant bits when the code is stable as we will not wish to track whether a bit (or integer) is stable in Verilog when the Java process verifies that no modification attempts occur
   }

  Bit mergeLeft (Leaf Left)                                                                                             // Merge the leaf into the right of this leaf
   {final Leaf right = this;
    final Int    lc  = new Int(new Int.Constant(), "left count",  Left .countRemote());
    final Int    rc  = new Int(new Int.Constant(), "right count", right.countRemote());
    final Bit     r  = new Bit().clear();

    new If (lc.Add(rc).le(mergeLimit()))
     {void Then()
       {r.set();
        Left .compactLeft();
        right.compactRight();                                                                                           // Compact so both the slots and keys are in opposing extremal positions to avoid collisions when we merge
        final Slots.CompactData Ld = slots.new CompactData() {void update() {Left .data(target, Left .data(source));}}; // Compact data to match
        final Slots.CompactData rd = slots.new CompactData() {void update() {right.data(target, right.data(source));}}; // Compact data to match
        Left .slots.compactKeysLeftRemote( Ld);
        right.slots.compactKeysRightRemote(rd);

        right.copyMergeData(Left, Zero, lc);                                                                            // Copy the data values associated with the slots
        right.slots.mergeFromLeftEven(Left.slots);                                                                      // Merge the slots
       }
     };
    return new Bit(new Bit.Constant(), "r", r);
   }

  int splitSize () {return maxSize()>>>1;}                                                                              // Size of a split leaf

//D1 Iterate                                                                                                            // Iterate over a leaf

  interface Iterator {void process(Int Key, Int Data);}                                                                 // Process a key,data pair when iterating over the leaf

  void iterate (Iterator Iterator)                                                                                      // Iterate over a leaf
   {final Bint f = slots.firstSlot().dup();
    new If (f.valid())
     {void Then()
       {new For(maxSize)
         {void body(Int Index, Bit Continue)
           {final Int i = f.i();
            final Int k = new Int(new Int.Constant(), "k", keyValue(i));
            final Int d = new Int(new Int.Constant(), "d", data(keyIndex(i)));
            new I() {void a() {Iterator.process(k, d);}  boolean trace() {return false;}};
            f.copy(slots.nextSlot(i));
            Continue.set(f.valid());
           }
         };
       }
     };
   }

//D1 Print                                                                                                              // Print the leaf

  StringBuilder print ()                                                                                                // Print a leaf
   {subStart("Leaf.print");

    final StringBuilder s = new StringBuilder();
    new I() {void a() {s.setLength(0); s.append(f("Leaf  "));}  boolean trace() {return false;}};
    final Int i = getLocation();

    new If (i.gt(0))
     {void Then()                                                                                                       // Print the index if it is not the root
       {new I() {void a() {s.append(f(" at: %3d", i.i()));} boolean trace() {return false;}};
       }
      void Else()
       {new I() {void a() {s.append(" ".repeat(8)); }       boolean trace() {return false;}};
       }
     };

    final Int c = count();

    new I()                                                                                                             // Key/Data pairs in key order
     {void a()
       {s.append(f(" size: %3d, count: %3d\n", maxSize(), c.i()));
        s.append(" Ref   Key  Data\n");

        for (int i : range(slots.numberOfSlotsToKeys()))
         {if (slots.getSlotToKeysInUse(i))
           {final String f = "%4d  %4d  %4d\n";
            final int    k = slots.getSlotToKeyIndex(i);
            final String t = f(f, k, slots.getSlotToKeyValue(i), data(k));
            s.append(t);
           }
         };
       }
      boolean trace() {return false;}
     };

    subFinish();
    return s;
   }

  public String toString () {return ""+print();}                                                                        // Print leaf

//D1 Tests                                                                                                              // Tests

  void testsStartHere () {super.testsStartHere();}                                                                      // Divider between code to be tested and code to drive testing

  static void test_leaf(boolean Ex)
   {sayCurrentTestName();
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    //testStop("AAAA", l.print());
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");
    l.find  (l.One).ok(11);
    l.find  (l.new Int(2)).ok(22);
    l.find  (l.new Int(3)).ok(33);
    l.find  (l.new Int(4)).ok(44);

    l.delete(l.One).ok(11);
    l.delete(l.new Int(2)).ok(22);
    l.delete(l.new Int(3)).ok(33);
    l.delete(l.new Int(4)).ok(44);

    l.delete(l.One).valid().ok(false);

    l.maxSteps(999_999);
    l.execute();
   }

  static void test_leaf()
   {          test_leaf(true);
              test_leaf(false);
   }

  static void test_compactLeft(boolean Ex)
   {sayCurrentTestName();
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.delete(l.new Int(2));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   3
 Ref   Key  Data
   3     1    11
   2     3    33
   1     4    44
""");
    l.compactLeft();
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   3
 Ref   Key  Data
   0     1    11
   2     3    33
   1     4    44
""");
    l.maxSteps(999_999);
    l.execute();
   }

  static void test_compactLeft()
   {          test_compactLeft(true);
              test_compactLeft(false);
   }

  static void test_compactRight(boolean Ex)
   {sayCurrentTestName();
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");
    l.compactRight();
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   4     1    11
   7     2    22
   5     3    33
   6     4    44
""");
    l.maxSteps(999_999);
    l.execute();
   }

  static void test_compactRight()
   {          test_compactRight(true);
              test_compactRight(false);
   }

  static void test_splitRight(boolean Ex)
   {sayCurrentTestName();
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.insert(l.new Int(6), l.new Int(66));
    l.insert(l.new Int(7), l.new Int(77));
    l.insert(l.new Int(5), l.new Int(55));
    l.insert(l.new Int(8), l.new Int(88));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");

    final Leaf r = new Leaf(new Build().maxSize(8).immediate(Ex).parent(l));
    r.at.set(0);
    l.splitRight(r).ok(4);
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");
    //l.new I() {void a() {testStop(r);}};
    l.check(r.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    l.maxSteps(999_999);
    l.execute();
   }

  static void test_splitRight()
   {          test_splitRight(true);
              test_splitRight(false);
   }

  static void test_splitLeft(boolean Ex)
   {sayCurrentTestName();
    final Leaf r = new Leaf(new Build().maxSize(8).immediate(Ex));
    r.at.set(0);
    r.insert(r.new Int(2), r.new Int(22));
    r.insert(r.new Int(4), r.new Int(44));
    r.insert(r.new Int(3), r.new Int(33));
    r.insert(r.One, r.new Int(11));
    r.insert(r.new Int(6), r.new Int(66));
    r.insert(r.new Int(7), r.new Int(77));
    r.insert(r.new Int(5), r.new Int(55));
    r.insert(r.new Int(8), r.new Int(88));
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex).parent(r));
    l.at.set(0);
    r.splitLeft(l).ok(4);
    //r.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    r.maxSteps(999_999);
    r.execute();
   }

  static void test_splitLeft()
   {          test_splitLeft(true);
              test_splitLeft(false);
   }

  static void test_mergeRight(boolean Ex)
   {sayCurrentTestName();
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.insert(l.new Int(6), l.new Int(66));
    l.insert(l.new Int(7), l.new Int(77));
    l.insert(l.new Int(5), l.new Int(55));
    l.insert(l.new Int(8), l.new Int(88));
    l.check(l.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    final Leaf r = new Leaf(new Build().maxSize(8).immediate(Ex).parent(l));
    r.at.set(0);
    l.splitRight(r).ok(4);
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");

    r.check(r.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");

    l.mergeRight(r);
    l.check(l.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    l.maxSteps(999_999);
    l.execute();
   }

  static void test_mergeRight()
   {          test_mergeRight(true);
              test_mergeRight(false);
   }

  static void test_mergeLeft(boolean Ex)
   {sayCurrentTestName();
    final Leaf r = new Leaf(new Build().maxSize(8).immediate(Ex));
    r.at.set(0);
    r.at.set(r.new Int(0));
    r.insert(r.new Int(2), r.new Int(22));
    r.insert(r.new Int(4), r.new Int(44));
    r.insert(r.new Int(3), r.new Int(33));
    r.insert(r.One, r.new Int(11));
    r.insert(r.new Int(6), r.new Int(66));
    r.insert(r.new Int(7), r.new Int(77));
    r.insert(r.new Int(5), r.new Int(55));
    r.insert(r.new Int(8), r.new Int(88));
   // r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex).parent(r));
    l.at.set(0);
    l.at.set(l.new Int(0));
    r.splitLeft(l);
    //r.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Leaf           size:   8, count:   4
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    r.mergeLeft(l);
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    r.maxSteps(999_999);
    r.execute();
   }

  static void test_mergeLeft()
   {          test_mergeLeft(true);
              test_mergeLeft(false);
   }

  static void test_find(boolean Ex)
   {sayCurrentTestName();
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.insert(l.new Int(6), l.new Int(66));
    l.insert(l.new Int(7), l.new Int(77));
    l.insert(l.new Int(5), l.new Int(55));
    l.insert(l.new Int(8), l.new Int(88));
    l.check(l.print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
    l.find(l.Zero).notValid().ok(true);
    l.find(l.One).ok(11);
    l.find(l.new Int(2)).ok(22);
    l.find(l.new Int(3)).ok(33);
    l.find(l.new Int(4)).ok(44);
    l.find(l.new Int(5)).ok(55);
    l.find(l.new Int(6)).ok(66);
    l.find(l.new Int(7)).ok(77);
    l.find(l.new Int(8)).ok(88);
    l.find(l.new Int(9)).notValid().ok(true);

    l.delete(l.new Int(2)).ok(22); l.find(l.new Int(2)).notValid().ok(true); l.count().ok(7);
    l.delete(l.One).ok(11); l.find(l.One).notValid().ok(true); l.count().ok(6);
    l.delete(l.new Int(4)).ok(44); l.find(l.new Int(4)).notValid().ok(true); l.count().ok(5);
    l.delete(l.new Int(3)).ok(33); l.find(l.new Int(3)).notValid().ok(true); l.count().ok(4);
    l.delete(l.new Int(8)).ok(88); l.find(l.new Int(8)).notValid().ok(true); l.count().ok(3);
    l.delete(l.new Int(6)).ok(66); l.find(l.new Int(6)).notValid().ok(true); l.count().ok(2);
    l.delete(l.new Int(7)).ok(77); l.find(l.new Int(7)).notValid().ok(true); l.count().ok(1);
    l.delete(l.new Int(5)).ok(55); l.find(l.new Int(5)).notValid().ok(true); l.count().ok(0);
    l.check(l.print(), """
Leaf           size:   8, count:   0
 Ref   Key  Data
""");

    l.maxSteps(999_999);
    l.execute();
   }

  static void test_find()
   {          test_find(true);
              test_find(false);
   }

  static void test_iterate(boolean Ex)
   {sayCurrentTestName();
    new Leaf(new Build().maxSize(8).immediate(Ex))
     {protected void leafCode()
       {at.set(0);
        insert(new Int(2), new Int(22));
        insert(new Int(4), new Int(44));
        insert(new Int(3), new Int(33));
        insert(One, new Int(11));
        insert(new Int(6), new Int(66));
        insert(new Int(7), new Int(77));
        insert(new Int(5), new Int(55));
        insert(new Int(8), new Int(88));
        check(print(), """
Leaf           size:   8, count:   8
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
   7     8    88
""");
        final StringBuilder s = new StringBuilder();
        iterate((k,d)->s.append(f("%4d  %4d\n", k.i(), d.i())));
        ok(()->s, """
   1    11
   2    22
   3    33
   4    44
   5    55
   6    66
   7    77
   8    88
""");

        maxSteps(999_999);
        execute();
       }
     };
   }

  static void test_iterate()
   {          test_iterate(true);
              test_iterate(false);
   }

  static void test_fixedFields(boolean Ex)
   {sayCurrentTestName();
    final int A = 22, B = 21;
    final Leaf l = new Leaf(new Build().maxSize(8).immediate(Ex))
     {protected void leafCode()
       {final Leaf l = this;
        l.at.set(0);
        l.data(One, new Int(A));
        l.data(One)     .ok(A);
        final Leaf r = new Leaf(new Build().maxSize(8).immediate(Ex).parent(l));
        r.at.set(0);
        r.copy(l);

        l.clear();
        l.data(One)  .ok(0);
        r.data(One)  .ok(A);
        execute();
       }
     };
   }

  static void test_fixedFields()
   {          test_fixedFields(true);
              test_fixedFields(false);
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) test_leaf();
    if (runTest( 2)) test_compactLeft();
    if (runTest( 3)) test_compactRight();
    if (runTest( 4)) test_splitRight();
    if (runTest( 5)) test_splitLeft();
    if (runTest( 6)) test_mergeRight();
    if (runTest( 7)) test_mergeLeft();
    if (runTest( 8)) test_find();
    if (runTest( 9)) test_iterate();
    if (runTest(10)) test_fixedFields();
   }

  static void newTests()                                                                                                // Tests being worked on
   {oldTests();
   }

  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {deleteAllFilesInVerilogTestsFolder();                                                                             // Delete generated Verilog files created by a prior run of the current test
      if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      if (coverageAnalysis) coverageAnalysis(12);                                                                       // Coverage analysis
      testSummary();                                                                                                    // Summarize test results
      System.exit(testsFailed);
     }
    catch(Exception e)                                                                                                  // Get a traceback in a format clickable in Geany
     {System.err.println(e);
      System.err.println(fullTraceBack(e));
      System.exit(1);
     }
   }
 }
