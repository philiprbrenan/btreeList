//----------------------------------------------------------------------------------------------------------------------
// Branch of a btree implemented using distributed sparse slots.
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
// Compact left and right should be done in parallel
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;

class Branch extends Program implements Program.Locatable                                                               // A branch in a btree that translates keys into values to be implemented as an application-specific integrated circuit
 {final int         maxSize;                                                                                            // The maximum number of entries in a branch of the tree
  final Slots         slots;                                                                                            // Slots used to order keys in branch
  final Int              at = new Int("Branch at");                                                                     // Node containing branch in memory
  Memory.Ref  mainMemoryRef = null;                                                                                     // Byte memory reference containing the tree
  final Memory.Ref refSlots;                                                                                            // The slot associated with each key being used
  final Memory.Ref  refData;                                                                                            // Bitset showing which slots are being mapped to keys
  final Memory.Ref   refTop;                                                                                            // Target for keys greater than all the keys in the branch bitset
  final Memory.Ref refLevel;                                                                                            // Level of this branch.  The first layer of branches above the leaves has level 1, the next layer of branches level 2 and so on
  final Build         build;                                                                                            // Build used to construct this branch
  final Int         MaxSize;                                                                                            // Constant maximum size of branch

//D1 Construction                                                                                                       // Construct and layout a branch

  final static class Build                                                                                              // Parameters describing a branch
   {Integer                 maxSize;                                                                                    // Maximum number of keys in branch
    Int                          at;                                                                                    // The location of the branch
    boolean               immediate = true;                                                                             // Immediate execution mode
    Program                  parent;                                                                                    // Parent program if any
    Memory.Ref        mainMemoryRef;                                                                                    // Program memory to be used
    MemoryPositions memoryPositions;                                                                                    // Layout of memory
    Slots.Build               slots;                                                                                    // Bytes needed for slots

    Build immediate (boolean Immediate) {immediate     = Immediate; return this;}
    Build   maxSize (int       MaxSize) {maxSize       = MaxSize;   return this;}
    Build    memory (Memory.Ref    Ref) {mainMemoryRef = Ref;       return this;}
    Build    parent (Program    Parent) {parent        = Parent;    return this;}
    Build        at (Int            At) {at            = At;        return this;}

    Program.Build build()                                                                                               // Create a description of the needed containing program
     {final Program.Build p = new Program.Build();                                                                      // Description of containing program
      final Slots.Build   s = slots = new Slots.Build().numberOfKeys(maxSize);
      final Program.Build S = s.build();                                                                                // Has the side effect of computing the size of the slots
      memoryPositions       = new MemoryPositions();
      if (mainMemoryRef == null) p.memory(size());
      if (parent        != null) p.parent(parent);
      p.immediate(immediate);
      return p;
     }

    class MemoryPositions                                                                                               // Layout of memory
     {final int posMark  = 0;                                                                                           // A tree consists of nodes: leaves and branches. This field tells us which one we have
      final int posSlots = posMark  + 1;                                                                                // Slots holding the keys for this branch
      final int posData  = posSlots + slots.size();                                                                     // Links to children - branches or leaves
      final int posTop   = posData  + dataUnits();                                                                      // Top link - always guaranteed to be present
      final int posLevel = posTop   + 1;                                                                                // The level of the branch. Leaves have level 0. The first layer of branches level 1. The next 2 etc.
      final int size     = posLevel + 1;                                                                                // Size of memory
     }

    int      size () {return memoryPositions.size;}                                                                     // Bytes needed for the slots
    int dataUnits () {return maxSize;}                                                                                  // Bytes needed for the data
   }

  Branch (Build Build)                                                                                                  // Create a description of a branch
   {super(Build.build());                                                                                               // Program for branch
    build         = Build;
    maxSize       = Build.maxSize;
    if (maxSize % 2 == 0) stop("MaxSize should be odd not even:", maxSize);                                             // Not strictly true but slightly easier to cope with and so frequently used
    if (maxSize < 3)      stop("MaxSize must be at least 3:",     maxSize);
    final Build.MemoryPositions m = build.memoryPositions;
    mainMemoryRef = Build.mainMemoryRef != null ? Build.mainMemoryRef : mainMemory.new Ref();                           // Either a reference to some memory has been supplied or create a reference to some locally allocated memory to contain the bitset
    refSlots      = mainMemoryRef.step(m.posSlots);                                                                     // Slots provide an ordering of the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refTop        = mainMemoryRef.step(m.posTop);                                                                       // Top - target when the key is larger than all the keys in the branch
    refLevel      = mainMemoryRef.step(m.posLevel);                                                                     // Level of this branch in the tree.  The first layer of branches above the leaves has level one, the next layer level two and so on, all the way up to the root
    refData       = mainMemoryRef.step(m.posData);                                                                      // Slots in use
    if (build.at != null) at.set(build.at);                                                                             // The location of the branch if supplied
    slots         = new Slots(new Slots.Build().numberOfKeys(maxSize).memory(refSlots).parent(program()).at(at));       // Slots for branch
    MaxSize       = new Int("maximum size of branch:", maxSize());                                                      // Constant maximum size of branch
    branchCode();                                                                                                       // Generate machine code if any assembler code has been supplied
   }

  public Int        getLocation ()                     {return at;}                                                     // The location of this node in memory
  Bit                     empty ()                     {return slots.empty();}                                          // Is the body of the branch empty
  Bit                      full ()                     {return slots.full ();}                                          // Is the body of the branch full
  Int                     count ()                     {return slots.count();}                                          // Number of key/data pairs in the branch
  int                   maxSize ()                     {return maxSize;}                                                // Number of key/data pairs in the branch
  Int                      data (Int Index)            {return refData.getInt(Index);}                                  // Get data at an index
  private Int          slotData (Int Index)            {return data(keyIndex( Index));}                                 // Get data at a slot index
  private int              data (int Index)            {return refData.getInt(Index);}                                  // Get data at an index
  private void             data (Int Index, Int Value) {refData.putInt(Index, Value);}                                  // Set data at the specified index
  int               bytesNeeded ()                     {return build.size();}                                           // Number of bytes needed to contain a branch
  void                    clear ()                     {mainMemoryRef.clear(bytesNeeded());}                            // Clear memory associated with the branch and mark as a branch to create a new branch in a known state ready for use
  void                     copy (Branch Source)        {mainMemoryRef.copy(Source.mainMemoryRef, bytesNeeded());}       // Copy one branch into another branch
  Int                       top ()                     {return refTop  .getInt();}                                      // Get value of top
  void                      top (Int Top)              {refTop  .putInt(Top);}                                          // Set value of top
  Int                     level ()                     {return refLevel.getInt();}                                      // Get value of level
  void                    level (Int Level)            {refLevel.putInt(Level);}                                        // Set value of level
  Branch                 branch ()                     {return this;}                                                   // This branch

  Bint                firstSlot ()                     {return slots.firstSlot();}                                      // First occupied slot
  Bint                 nextSlot (Int Pos)              {return slots.nextSlot(Pos);}                                    // Next occupied slot after the given slot
  Bint                 prevSlot (Int Pos)              {return slots.prevSlot(Pos);}                                    // Previous occupied slot before the given slot
  Bint                 lastSlot ()                     {return slots.lastSlot();}                                       // Last occupied slot

  void         deleteSlotAndKey (Int Slot)             {slots.delSlotAndKey(Slot);}                                     // Delete the slot and its associated key
  void            setSlotAndKey (Int Slot, Int KeyIndex, Int Value) {slots.setSlotAndKey(Slot, KeyIndex, Value);}       // Write a specified value into the specified slot and key in the branch

  protected void     branchCode ()                     {}                                                               // Override this method to provide code for testing the branch

  void                lockBranch()                     {program(). getLock(at);}                                        // Lock a branch
  void              unlockBranch()                     {program().freeLock(at);}                                        // Unlock a branch

  void dataRemote (Int Index, Int Value)                                                                                // Set the value of a data field which links this branch to the nodes below it
   {new RemoteExecution(at, computables(Index, Value, refSlots.base))
     {void remoteExecutionBody()
       {data(Index, Value);
       }
     };
   }

  Int dataRemote (Int Index)                                                                                            // Get the index of the indexed child of the specified branch
   {final Int d = new Int("data");
    new RemoteExecution(at, computables(Index, mainMemoryRef), d)
     {void remoteExecutionBody()
       {d.set(data(Index));
       }
     };
    return d;
   }

  Int topRemote ()                                                                                                      // Get value of top for a remote branch
   {final Int t = new Int("top");
    new RemoteExecution(at, computables(refSlots.base), t)
     {void remoteExecutionBody()
       {t.set(top());
       }
     };
    return t;
   }

  void topRemote (Int Top)                                                                                              // Get value of top for a remote branch
   {new RemoteExecution(at, computables(Top, mainMemoryRef))
     {void remoteExecutionBody()
       {refTop.putInt(Top);
       }
     };
   }

  Bit emptyRemote ()                                                                                                    // Is a remote branch empty
   {final Bit e = new Bit("empty branch");

    new RemoteExecution(at, computables(refSlots.base), e)
     {void remoteExecutionBody()
       {e.set(empty());
       }
     };
    return e;
   }

  Bit fullRemote ()                                                                                                     // Is a remote branch empty
   {final Bit e = new Bit("full branch");

    new RemoteExecution(at, computables(refSlots.base), e)
     {void remoteExecutionBody()
       {e.set(full());
       }
     };
    return e;
   }

  Int countRemote ()                                                                                                    // Count of key, value pairs in a remote branch
   {final Int c = new Int("count key/value pairs in branch");
    new RemoteExecution(at, computables(refSlots.base), c)
     {void remoteExecutionBody()
       {c.set(slots.count());
       }
     };
    return c;
   }

  void levelRemote (Int Level)                                                                                          // Set the level of a remote branch
   {new RemoteExecution(at, computables(Level, mainMemoryRef))
     {void remoteExecutionBody()
       {level(Level);
       }
     };
   }

  Int levelRemote ()                                                                                                    // Get the level of a remote branch
   {final Int l = new Int("level of branch");
    new RemoteExecution(at, computables(mainMemoryRef), l)
     {void remoteExecutionBody()
       {l.set(level());
       }
     };
    return l;
   }

  void levelDecRemote ()                                                                                                // Decrement the level of a remote branch
   {new RemoteExecution(at, computables(mainMemoryRef))
     {void remoteExecutionBody()
       {if (immediate && level().i() < 1) stop("Level is zero");
        level(level().Dec());
       }
     };
   }

  void moveLastChildInBodyOfParentToTop()                                                                               // Move last child in body of parent to top
   {new RemoteExecution(new Int(at), computables(mainMemoryRef))
    {void remoteExecutionBody()
      {final Bint s = lastSlot();                                                                                       // Last slot in body of parent
        new If (s)
         {void Then()
           {final Int d = data(keyIndex(s.i()));                                                                        // Uppermost child in body of parent
            top(d);                                                                                                     // Make uppermost child top
            deleteSlotAndKey(s.i());                                                                                    // Remove uppermost child in body of parent now it has  been made top
           }
         };
      }
    };
   }

  void clearRemote ()                                                                                                   // Clear a branch remotely
   {new RemoteExecution(at, computables(mainMemoryRef))
     {void remoteExecutionBody()
       {mainMemoryRef.clear(bytesNeeded());
       }
     };
   }

//D1 Delete, find, insert                                                                                               // Delete, find, insert keys and data in a branch

  Bint                  find (Int Key)   {return getDataFromKey(Key, false);}                                           // Get the data associated with a key
  Bint                delete (Int Key)   {return getDataFromKey(Key, true);}                                            // Get the data associated with a key and delete the key if it exists.  At this point we do not clean up the value corresponding to the key because the determination of whether the value is valid or not is done solely in the slots and, as there is no preferred value to set into the values array to mark it as not in use, it is sufficient to leave the existing value there.
  void            deleteSlot (Int Slot)  {slots.delete(Slot);}                                                          // Delete a slot in the branch given the index of the slot

  private Slots.Find findKey (Int Key)   {return slots.new Find(Key);}                                                  // Locate the specified key in the branch
  Int               keyIndex (Int Index) {return slots.getSlotToKeyIndex(Index);}                                       // The index of the key from the index of the slot in the branch
  Int               keyValue (Int Index) {return slots.getSlotToKeyValue(Index);}                                       // The value of the key from the index of the slot in the branch
  private Int         getKey (Int Index) {return slots.getKeyValue(Index);}                                             // The value of the indexed key without stepping through the slots first

  void deleteSlotRemote (Int Slot)                                                                                      // Delete a slot from a branch
   {new RemoteExecution(at, computables(Slot, mainMemoryRef))
     {void remoteExecutionBody()
       {deleteSlot (Slot);
       }
     };
   }

  Int getKeyRemote (Int Index)                                                                                          // Get the value of the indexed key
   {final Int k = new Int("branch key");                                                                                // Indexed key from branch
    new RemoteExecution(at, computables(Index, mainMemoryRef), k)
     {void remoteExecutionBody()
       {k.set(getKey(Index));
       }
     };
    return k;                                                                                                           // Return data associated with key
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

  class FirstEntry                                                                                                      // First entry in a branch
   {final Bint slot;                                                                                                    // First used slot is the first entry if it exists else use top
    final Int  down = new Int("down");                                                                                  // Data associated with first entry
    FirstEntry()
     {slot = firstSlot();                                                                                               // First slot
      new If (slot)                                                                                                     // Body of branch is not empty
       {void Then() {down.set(slotData(slot.i()));}                                                                     // Step to first child
        void Else() {down.set(top());}                                                                                  // Step through top as there are no entries in the body of the branch
       };
     }
   }

  class StepDown                                                                                                        // Step down from one layer of the tree to the next lower one
   {final Int   key = new Int ("key");                                                                                  // The key we are stepping down with
    final Int  node = new Int ("node");                                                                                 // The next node down
    final Bint slot = new Bint("slot");                                                                                 // The slot used to step down.  If not set then stepped through top
    final Bit eqKey = new Bit ("eqKey");                                                                                // Indicates whether the search key was equal to the key being stepped through. If the search key is not equal then it must have been less than

    public String toString ()
     {final StringBuilder s = new StringBuilder();
      s.append("StepDown key: "+key+" node: "+node+" slot: "+slot+"\n"+Branch.this);
      return ""+s;
     }

    StepDown (Int Key)                                                                                                  // Return a reference to the next branch down whose sub tree might contain the specified key
     {key.set(Key);                                                                                                     // Record the search key
      new RemoteExecution(at, computables(Key, mainMemoryRef), node, slot, eqKey)
       {void remoteExecutionBody() {stepDown(Key);}                                                                     // Lock the branch
       };
     }

    void stepDown (Int Key)                                                                                             // Return a reference to the next branch down whose sub tree might contain the specified key
     {lockBranch();                                                                                                     // Lock the branch
      final Slots.Find f = slots.new Find(Key);                                                                         // Find result
      slot.invalidate();
      eqKey.set(f.equal);                                                                                               // Did we find the key exactly
      new If (f.empty)                                                                                                  // Found the index of a key that is greater than or equal to the search key
       {void Then()                                                                                                     // Step through top because the body of the branch is empty
         {node.set(top());
         }
        void Else()
         {new If (f.equal.or(f.lower))                                                                                  // Found the index of a key that is greater than or equal to the search key. Lower refers to the relative position of the search key versus the found key
           {void Then()
             {slot.set(f.slot.i());                                                                                     // Step through slot
              node.set(data(slots.getSlotToKeyIndex(f.slot.i())));                                                      // Next node
             }
            void Else()                                                                                                 // Found the index of a key that was less than the search key, so the next index up, if it exists must be the one we want
             {final Bint n = slots.nextSlot(f.slot.i());                                                                // Next slot
              new If (n)                                                                                                // Next slot is valid
               {void Then() {node.set(data(slots.getSlotToKeyIndex(n.i()))); slot.set(n.i());}                          // Node at next level down
                void Else() {node.set(top());}                                                                          // No next key so step down through top
               };
             }
           };
         }
       };
      getLock(node);                                                                                                    // Lock the node we have stepped to unless we know that it is already locked
     }

    void delete() {slots.delete(slot.i());}                                                                             // Delete the slot associated with the key
   } // StepDown

  void stepDownAndDeleteRemote(Int Key)                                                                                 // Delete the slot containing the specified key assuming it is present
   {final StepDown d = new StepDown(Key);
    new RemoteExecution(at, computables(Key, d.slot, mainMemoryRef))
     {void remoteExecutionBody()
       {d.delete();
       }
     };
   }

  void insert (Int Key, Int Data)                                                                                       // Insert a key, data pair into a branch assuming the key is not already present. Return the slot insertion details
   {if (immediate() && slots.new Find(Key).equal.b()) stop("Key already exists in branch:", Key, print());              // The key must not already be present
    new RemoteExecution(at, computables(Key, Data, mainMemoryRef))
     {void remoteExecutionBody()
       {final Slots.Insert i = slots.insert(Key);
        final Int          k = keyIndex(i.slot.i());
        data(k, Data);
       }
     };
   }

  Int insert (Int Key, Int Data, Bint BelowSlot)                                                                        // Insert a key, data pair into a branch when the slot below which to make the insertion is known, assuming the key is not already present, returning the index of the containing slot. If the specified slot is not valid, the key, data pair are added at the end of the slots. This method generates less code than a normal insert does because it does not need to do a find to locate the slot in which to place the key
   {if (immediate() && slots.new Find(Key).equal.b()) stop("Key already exists in branch:", Key, print());              // The key must not already be present
    final Int r = new Int();                                                                                            // The slot containing the inserted key
    new If (BelowSlot)                                                                                                  // Insert below the specified slot if it is valid
     {void Then()
       {if (immediate() && !slots.getSlotToKeysInUse(BelowSlot.i()).b())
         {stop("Slot should be set but is empty:", BelowSlot, slots);
         }
        final Slots.Find f = slots.new Find().requestBelowNotAbove(BelowSlot.i(), true);                                // Construct the find to indicate how and where to perform the insertion as if we had just done a find
        r.set(f.insertRemote(Key));                                                                                     // Insert knowing the insertion slot in advance
        final Int k = slots.getSlotToKeyIndexRemote(r);
        dataRemote(k, Data);                                                                                            // Place data in the location that corresponds to the key slot used to complete the insertion
       }
      void Else()                                                                                                       // No below slot supplied so insert in the middle if empty otherwise at the end
       {new If (slots.emptyRemote())                                                                                    // Easy insert as the slots are empty
         {void Then()
           {r.set(slots.insertEmpty(Key));                                                                              // Insert immediately in the center
            data(Zero, Data);                                                                                           // Place data in the location that corresponds to the key slot used to complete the insertion
           }
          void Else()                                                                                                   // Insert above the last key, which is known to exist because the slots are not empty
           {final Int l = slots.lastSlotRemote().i();
            final Slots.Find f = slots.new Find().requestBelowNotAbove(l, false);                                       // Construct the find to indicate how and where to perform the insertion as if we had just done a find
            r.set(f.insertRemote(Key));                                                                                 // Insert knowing the insertion slot in advance
            final Int k = slots.getSlotToKeyIndexRemote(r);
            dataRemote(k, Data);                                                                                        // Place data in the location that corresponds to the key slot used to complete the insertion
           }
         };
       }
     };
    return r;                                                                                                           // Return the slot in the branch in which the key, data pair was actually inserted
   }

  Int insertEmpty (Int Key, Int Data)                                                                                   // Insert a key, data pair into a branch known to be empty
   {subStart("Branch.insertEmpty");
    if (immediate() && !slots.empty().b()) stop("Branch must be empty, but it is not");                                 // Check that the branch is empty
    final Int r = new Int();                                                                                            // The slot containing the inserted key
    r.set(slots.insertEmptyRemote(Key));                                                                                // Insert immediately in the center
    dataRemote(Zero, Data);                                                                                             // Place data in first key slot
    subFinish();
    return r;                                                                                                           // Return the slot in the branch in which the key, data pair was actually inserted
   }

//D1 Compact, Split, Merge                                                                                              // Compact, split or merge branches

//D2 Compact                                                                                                            // Compact a branch to the left or right

  private void compactLeft ()                                                                                           // Compact a branch to the left
   {subStart("Branch.compactLeft");
    slots.compactSlotsLeftRemote();                                                                                     // Compact the slots to match
    final Slots.CompactData sd = slots.new CompactData() {void update() {data(target, data(source));}};                 // Compact data to match
    slots.compactKeysLeftRemote(sd);                                                                                    // Compact the slots to match
    subFinish();
   }

  private void compactRight ()                                                                                          // Compact a branch to the right
   {subStart("Branch.compactRight");
    slots.compactSlotsRightRemote();                                                                                    // Compact the slots to match
    final Slots.CompactData sd = slots.new CompactData() {void update() {data(target, data(source));}};                 // Compact data to match
    slots.compactKeysRightRemote(sd);                                                                                   // Compact the slots to match
    subFinish();
   }

//D2 Split                                                                                                              // Split a full branch into two branches

  private Int splittingKey ()                                                                                           // Splitting key for a branch assuming that the branch has been compacted to the right
   {subStart("Branch.splittingKey");
    if (immediate() && full().flip().b()) stop("Branch not full");                                                      // The branch must be full
    final Int r = new Int(new Int.Constant(), "r", slots.getSlotToKeyValue(count().down()));
    subFinish();
    return r;
   }

  Int splitRight (Branch Right)                                                                                         // Split a full branch rightwards into a supplied branch and return the splitting key
   {subStart("Branch.splitRight");
    if (immediate() && count().i() < 2) stop("Branch must have at least two children before it can be split");          // The branch must have sufficient entries
    final Branch L = this, R = Right;
    R.refData.copy(L.refData, L.build.dataUnits());                                                                     // Copy data - the positions of the keys is not changed by a split so the original key,data positions are still in effect after the copy
    final Int sk = L.slots.splitRightOdd(R.slots);                                                                      // Split the slots and get the index of the splitting key
    R.topRemote(L.topRemote());                                                                                         // Right top becomes left top
    L.topRemote(L.dataRemote(sk));                                                                                      // Left top is data from splitting key
    R.refLevel.copy(L.refLevel, 1);                                                                                     // Copy the level of the left branch into the level of the right branch
    subFinish();
    return new Int(new Int.Constant(), "Splitting Key", L.getKeyRemote(sk));                                            // Splitting key
   }

  Int splitLeft (Branch Left)                                                                                           // Split a full branch leftwards into a supplied branch and return the splitting key
   {subStart("Branch.splitLeft");
    if (immediate() && count().i() < 2) stop("Branch must have at least two children before it can be split");          // The branch must have sufficient entries
    final Branch L = Left, R = this;
    L.refData.copy(R.refData, R.build.dataUnits());                                                                     // Copy data - the positions of the keys is not changed by a split so the original key,data positions are still in effect after the copy
    final Int sk = R.slots.splitLeftOdd(L.slots);                                                                       // Split the slots and get the index of the splitting key
    L.topRemote(R.dataRemote(sk));                                                                                      // Left top is data from splitting key
    final Int r = new Int(new Int.Constant(), "Splitting Key", R.getKeyRemote(sk));                                     // Splitting key
    L.refLevel.copy(R.refLevel, 1);                                                                                     // Copy the level of the right branch into the level of the left branch
    subFinish();
    return r;                                                                                                           // Splitting key
   }

//D2 Merge                                                                                                              // Merge two branches

  Int mergeLimit () {return MaxSize;}                                                                                   // Combined branch size limit for a merge

  private void copyMergeData (Branch Source, Int Start, Int End)                                                        // Copy the data values directly in the specified key range from the specified source and place them in the exact same position in the target
   {subStart("Branch.copyMergeData");
    new ForCount (Start, End)
     {void body(Int Index)
       {dataRemote(Index, Source.dataRemote(Index));                                                                    // The keys have been compacted left and right so we can copy them from the source position into the same position in the target without collisions
       }
     };
    subFinish();
   }

  Bit mergeRight (Branch Right, Int Sk)                                                                                 // Merge the specified branch into the right of this branch separating the two by the specified splitting key
   {subStart("Branch.mergeRight");
    final Branch left = this;
    final Int      lc = new Int(new Int.Constant(), "left count",  left .countRemote());
    final Int      rc = new Int(new Int.Constant(), "right count", Right.countRemote());
    final Bit       r = new Bit().clear();

    new If (lc.Add(rc).lt(mergeLimit()))
     {void Then()
       {r.set();
        final Slots ls = left .slots;
        final Slots Rs = Right.slots;
        left .compactLeft();    Right.compactRight();                                                                   // Compact so both the slots and keys are in opposing extremal positions to avoid collisions when we merge
        final Slots.CompactData ld = slots.new CompactData() {void update() {left .data(target, left .data(source));}}; // Compact data to match
        final Slots.CompactData Rd = slots.new CompactData() {void update() {Right.data(target, Right.data(source));}}; // Compact data to match
        ls.compactKeysLeftRemote( ld);
        Rs.compactKeysRightRemote(Rd);

        final Int lt = left .topRemote();                                                                               // Left top
        final Int Rt = Right.topRemote();                                                                               // Right top
        left.copyMergeData(Right, MaxSize.Sub(rc), MaxSize);                                                            // Copy the right data values into the left data values
        left.topRemote(Rt);                                                                                             // Set right top
        left.dataRemote(lc, lt);                                                                                        // Place left top in left data values
        ls.mergeFromRightOdd(Rs, Sk);                                                                                   // Merge the slots
       }
     };
    subFinish();
    return new Bit(new Bit.Constant(), "r", r);
   }

  Bit mergeLeft (Branch Left, Int Sk)                                                                                   // Merge the specified branch into the left of this branch separating the two by the specified splitting key
   {subStart("Branch.mergeLeft");
    final Branch right = this;
    final Int       lc = new Int(new Int.Constant(), "left count",  Left .countRemote());
    final Int       rc = new Int(new Int.Constant(), "right count", right.countRemote());
    final Bit        r = new Bit().clear();

    new If (lc.Add(rc).lt(mergeLimit()))
     {void Then()
       {r.set();
        final Slots Ls = Left .slots;
        final Slots rs = right.slots;
        Left .compactLeft();    right.compactRight();                                                                   // Compact so both the slots and keys are in opposing extremal positions to avoid collisions when we merge
        final Slots.CompactData Ld = slots.new CompactData() {void update() {Left .data(target, Left .data(source));}}; // Compact data to match
        final Slots.CompactData rd = slots.new CompactData() {void update() {right.data(target, right.data(source));}}; // Compact data to match
        Ls.compactKeysLeftRemote( Ld);
        rs.compactKeysRightRemote(rd);

        final Int lt = Left .topRemote();                                                                               // Left top
        final Int rt = right.topRemote();                                                                               // Right top
        right.copyMergeData(Left, Zero, lc);                                                                            // Copy the left data values into the right data values
        right.dataRemote(lc, lt);                                                                                       // Place left top in left data values
        rs.mergeFromLeftOdd(Ls, Sk);                                                                                    // Merge the slots
       }
     };
    subFinish();
    return new Bit(new Bit.Constant(), "r", r);
   }

  int splitSize () {return maxSize()>>>1;}                                                                              // Size of a split branch

//D1 Iterate                                                                                                            // Iterate over a branch

  interface Iterator                                                                                                    // Process a key,data pair when iterating over the branch
   {void process(Int Key, Int Data);
   }

  void iterate (Iterator Iterator)                                                                                      // Iterate over a branch
   {subStart("Branch.iterate");
    final Bint f = slots.firstSlot().dup();                                                                             // First slot in branch
    new If (f)
     {void Then()
       {new For(MaxSize)
         {void body(Int Index, Bit Continue)
           {final Int k = slots.getSlotToKeyValue(f.i()), d = data(slots.getSlotToKeyIndex(f.i()));
            new I() {void a() {Iterator.process(k, d);} boolean trace() {return false;}};
            f.copy(slots.nextSlot(f.i()));
            Continue.set(f.valid());
           }
         };
       }
     };
    subFinish();
   }

//D1 Print                                                                                                              // Print the branch

  StringBuilder print ()                                                                                                // Print the branch
   {subStart("Branch.print");

    final StringBuilder s = new StringBuilder();
    new I() {void a() {s.setLength(0); s.append(f("Branch")); } boolean trace() {return false;}};

    final Int i = getLocation();                                                                                        // Index in memory if present
    new If (i.gt(0))
     {void Then() {new I() {void a() {s.append(f(" at: %3d", i.i()));} boolean trace() {return false;}};}
      void Else() {new I() {void a() {s.append(" ".repeat(8));       } boolean trace() {return false;}};}
     };

    final Int c = count(), t = top(), v = level();

    new I()
     {void a()
       {s.append(f(" size: %3d",  maxSize()));
        s.append(f(", count: %3d", c.i()));
        s.append(f(", top: %3d",   t.i()));
        s.append(f(", level: %3d", v.i()));
        s.append("\n Ref   Key  Data\n");

        for (int i : range(slots.numberOfSlotsToKeys()))
         {if (slots.getSlotToKeysInUse(i))
           {final String f = "%4d  %4d  %4d\n";
            final int    k = slots.getSlotToKeyIndex(i);
            final String t = f(f, k, slots.getSlotToKeyValue(i), data(k));
            s.append(t);
           }
         }
       }
      boolean trace () {return false;}
     };
    subFinish();
    return s;
   }

  public String toString () {return ""+print();}                                                                        // Print branch

//D1 Tests                                                                                                              // Tests

  void testsStartHere () {super.testsStartHere();}                                                                      // Divider between code to be tested and code to drive testing

  static void test_branch (boolean Ex)
   {sayCurrentTestName();
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex));
    l.at.set(0);
                                           l.count().ok(0);
    l.insert(l.new Int(2), l.new Int(22)); l.count().ok(1);
    l.insert(l.new Int(4), l.new Int(44)); l.count().ok(2);
    l.insert(l.new Int(3), l.new Int(33)); l.count().ok(3);
    l.insert(l.One, l.new Int(11)); l.count().ok(4);
    l.level (l.One);
    l.level().ok(1);
    //new I() {void a() {testStop("AAAA", l);}};
    l.check(l.print(), """
Branch         size:   7, count:   4, top:   0, level:   1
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

    l.delete(l.One).ok(11); l.count().ok(3);
    l.delete(l.new Int(2)).ok(22); l.count().ok(2);
    l.delete(l.new Int(3)).ok(33); l.count().ok(1);
    l.delete(l.new Int(4)).ok(44); l.count().ok(0);

    l.delete(l.One).valid().ok(false);

    l.maxSteps(999_999);
    l.execute();
   }

  static void test_branch()
   {          test_branch(true);
              test_branch(false);
   }

  static void test_compactLeft(boolean Ex)
   {sayCurrentTestName();
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.delete(l.new Int(2));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   3, top:   0, level:   0
 Ref   Key  Data
   3     1    11
   2     3    33
   1     4    44
""");
    l.compactLeft();
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   3, top:   0, level:   0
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
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   4, top:   0, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
""");
    l.compactRight();
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   4, top:   0, level:   0
 Ref   Key  Data
   3     1    11
   6     2    22
   4     3    33
   5     4    44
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
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.insert(l.new Int(6), l.new Int(66));
    l.insert(l.new Int(7), l.new Int(77));
    l.insert(l.new Int(5), l.new Int(55));
    l.top(l.new Int(99));
    //testStop(l.print());
    l.check(l.print(), """
Branch         size:   7, count:   7, top:  99, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
""");
    final Branch r = new Branch(new Build().maxSize(7).immediate(Ex).parent(l));
    r.at.set(0);
    l.splitRight(r).ok(4);
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   3, top:  44, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
""");
    //l.new I() {void a() {testStop(r);}};
    l.check(r.print(), """
Branch         size:   7, count:   3, top:  99, level:   0
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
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
    final Branch r = new Branch(new Build().maxSize(7).immediate(Ex));
    r.at.set(0);
    r.insert(r.new Int(2), r.new Int(22));
    r.insert(r.new Int(4), r.new Int(44));
    r.insert(r.new Int(3), r.new Int(33));
    r.insert(r.One, r.new Int(11));
    r.insert(r.new Int(6), r.new Int(66));
    r.insert(r.new Int(7), r.new Int(77));
    r.insert(r.new Int(5), r.new Int(55));
    r.top(r.new Int(99));
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Branch         size:   7, count:   7, top:  99, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
""");
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex).parent(r));
    l.at.set(0);
    r.splitLeft(l).ok(4);
    //r.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   3, top:  44, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
""");
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Branch         size:   7, count:   3, top:  99, level:   0
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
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
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.insert(l.new Int(6), l.new Int(66));
    l.insert(l.new Int(7), l.new Int(77));
    l.insert(l.new Int(5), l.new Int(55));
    l.top(l.new Int(99));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   7, top:  99, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
""");
    final Branch r = new Branch(new Build().maxSize(7).immediate(Ex).parent(l));
    r.at.set(0);
    l.splitRight(r).ok(4);
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   3, top:  44, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
""");
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Branch         size:   7, count:   3, top:  99, level:   0
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
""");
    l.mergeRight(r, r.new Int(4));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   7, top:  99, level:   0
 Ref   Key  Data
   1     1    11
   0     2    22
   2     3    33
   3     4    44
   6     5    55
   4     6    66
   5     7    77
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
    final Branch r = new Branch(new Build().maxSize(7).immediate(Ex));
    r.at.set(0);
    r.insert(r.new Int(2), r.new Int(22));
    r.insert(r.new Int(4), r.new Int(44));
    r.insert(r.new Int(3), r.new Int(33));
    r.insert(r.One, r.new Int(11));
    r.insert(r.new Int(6), r.new Int(66));
    r.insert(r.new Int(7), r.new Int(77));
    r.insert(r.new Int(5), r.new Int(55));
    r.top(r.new Int(99));
    // r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Branch         size:   7, count:   7, top:  99, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
""");
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex).parent(r));
    l.at.set(0);
    r.splitLeft(l);
    //r.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   3, top:  44, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
""");
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Branch         size:   7, count:   3, top:  99, level:   0
 Ref   Key  Data
   6     5    55
   4     6    66
   5     7    77
""");
    r.mergeLeft(l, r.new Int(4));
    //r.new I() {void a() {testStop(r);}};
    r.check(r.print(), """
Branch         size:   7, count:   7, top:  99, level:   0
 Ref   Key  Data
   1     1    11
   0     2    22
   2     3    33
   3     4    44
   6     5    55
   4     6    66
   5     7    77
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
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex));
    l.at.set(0);
    l.insert(l.new Int(2), l.new Int(22));
    l.insert(l.new Int(4), l.new Int(44));
    l.insert(l.new Int(3), l.new Int(33));
    l.insert(l.One, l.new Int(11));
    l.insert(l.new Int(6), l.new Int(66));
    l.insert(l.new Int(7), l.new Int(77));
    l.insert(l.new Int(5), l.new Int(55));
    //l.new I() {void a() {testStop(l);}};
    l.check(l.print(), """
Branch         size:   7, count:   7, top:   0, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
""");
    l.find(l.Zero).notValid().ok(true);
    l.find(l.One).ok(11);
    l.find(l.new Int(2)).ok(22);
    l.find(l.new Int(3)).ok(33);
    l.find(l.new Int(4)).ok(44);
    l.find(l.new Int(5)).ok(55);
    l.find(l.new Int(6)).ok(66);
    l.find(l.new Int(7)).ok(77);
    l.find(l.new Int(8)).notValid().ok(true);

    l.delete(l.new Int(2)).ok(22); l.find(l.new Int(2)).notValid().ok(true); l.count().ok(6);
    l.delete(l.One).ok(11); l.find(l.One).notValid().ok(true); l.count().ok(5);
    l.delete(l.new Int(4)).ok(44); l.find(l.new Int(4)).notValid().ok(true); l.count().ok(4);
    l.delete(l.new Int(3)).ok(33); l.find(l.new Int(3)).notValid().ok(true); l.count().ok(3);
    l.delete(l.new Int(6)).ok(66); l.find(l.new Int(6)).notValid().ok(true); l.count().ok(2);
    l.delete(l.new Int(7)).ok(77); l.find(l.new Int(7)).notValid().ok(true); l.count().ok(1);
    l.delete(l.new Int(5)).ok(55); l.find(l.new Int(5)).notValid().ok(true); l.count().ok(0);
    l.check(l.print(), """
Branch         size:   7, count:   0, top:   0, level:   0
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
    new Branch(new Build().maxSize(7).immediate(Ex))
     {protected void branchCode()
       {at.set(0);
        insert(new Int(2), new Int(22));
        insert(new Int(4), new Int(44));
        insert(new Int(3), new Int(33));
        insert(One, new Int(11));
        insert(new Int(6), new Int(66));
        insert(new Int(7), new Int(77));
        insert(new Int(5), new Int(55));
        top(new Int(88));
        check(print(), """
Branch         size:   7, count:   7, top:  88, level:   0
 Ref   Key  Data
   3     1    11
   0     2    22
   2     3    33
   1     4    44
   6     5    55
   4     6    66
   5     7    77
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
    final Branch l = new Branch(new Build().maxSize(7).immediate(Ex))
     {protected void branchCode()
       {final Branch l = this;
        l.at.set(0);
        l.data(One, new Int(A));
        l.data(One)  .ok(A);
        final Branch r = new Branch(new Build().maxSize(7).immediate(Ex).parent(l));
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

  static void test_stepDown(boolean Ex)
   {sayCurrentTestName();
    final int    N = 4;
    final Branch a = new Branch(new Build().maxSize(N-1).immediate(Ex))
     {protected void branchCode()
       {at.set(0);
        insert(new Int(10), One);
        insert(new Int(20), new Int(2));
        insert(new Int(30), new Int(3));
        top   (             new Int(4));
        final Branch.StepDown s1 = new StepDown(new Int(02)); s1.node.ok(1); s1.slot.ok(1);
        final Branch.StepDown s2 = new StepDown(new Int(12)); s2.node.ok(2); s2.slot.ok(4);
        final Branch.StepDown s3 = new StepDown(new Int(22)); s3.node.ok(3); s3.slot.ok(5);
        final Branch.StepDown s4 = new StepDown(new Int(32)); s4.node.ok(4); s4.slot.notValid().ok(true);
        maxSteps(999_999);
        execute();
       }
     };
   }

  static void test_stepDown()
   {          test_stepDown(true);
              test_stepDown(false);
   }

  static void test_knownInsert(boolean Ex)
   {sayCurrentTestName();
    new Branch(new Build().maxSize(7).immediate(Ex))
     {protected void branchCode()
       {at.set(0);
        insertEmpty(new Int(4), new Int(44));
        check(print(), """
Branch         size:   7, count:   1, top:   0, level:   0
 Ref   Key  Data
   0     4    44
""");
        check(slots.printSlots(), """
Slots    : size:  7, count:  1
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    7   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   X   .   .   .   .   .   .
usedKeys :    X   .   .   .   .   .   .
keys     :    4   0   0   0   0   0   0
""");

        insert(new Int(2), new Int(22), new Bint().set(new Int(7)));
        check(print(), """
Branch         size:   7, count:   2, top:   0, level:   0
 Ref   Key  Data
   1     2    22
   0     4    44
""");
        check(slots.printSlots(), """
Slots    : size:  7, count:  2
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   1   0   0   0   0   0   0   0   0   0   0
keysSlots:    7   3   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   X   .   .   .   .   .   .
usedKeys :    X   X   .   .   .   .   .
keys     :    4   2   0   0   0   0   0
""");

        insert(new Int(6), new Int(66), new Bint());
        check(print(), """
Branch         size:   7, count:   3, top:   0, level:   0
 Ref   Key  Data
   1     2    22
   0     4    44
   2     6    66
""");
        check(slots.printSlots(), """
Slots    : size:  7, count:  3
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   1   0   0   0   0   0   0   0   2   0   0
keysSlots:    7   3  11   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   X   .   .   .   X   .   .
usedKeys :    X   X   X   .   .   .   .
keys     :    4   2   6   0   0   0   0
""");
        maxSteps(999_999);
        execute();
       }
     };
   }

  static void test_knownInsert()
   {          test_knownInsert(true);
              test_knownInsert(false);
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) test_branch();
    if (runTest( 2)) test_compactLeft();
    if (runTest( 3)) test_compactRight();
    if (runTest( 4)) test_splitRight();
    if (runTest( 5)) test_splitLeft();
    if (runTest( 6)) test_mergeRight();
    if (runTest( 7)) test_mergeLeft();
    if (runTest( 8)) test_find();
    if (runTest( 9)) test_iterate();
    if (runTest(10)) test_fixedFields();
    if (runTest(11)) test_stepDown();
    if (runTest(12)) test_knownInsert();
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
      printExecutionCoverageGlobal(4);                                                                                  // Find locations in the java code that generated instructions that were never tested
      testSummary();                                                                                                    // Summarize test results
      executionStatistics();                                                                                            // Program execution statistics
      System.exit(testsFailed);
     }
    catch(Exception e)                                                                                                  // Get a traceback in a format clickable in Geany
     {System.err.println(e);
      System.err.println(fullTraceBack(e));
      System.exit(1);
     }
   }
 }
