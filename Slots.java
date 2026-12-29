//----------------------------------------------------------------------------------------------------------------------
// Distributed sparse slots used to hold the key of the Btree.
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
// Distribute sequential occupied slots across any adjacent empty ones rather than the entire node
// Move the data array from leaf/branch into slots because we can recover memory from them as blockKeySize increases. Key compaction will then compact the data fields at the same time which will simplify the compaction code
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;

class Slots extends Program                                                                                             // Maps a sparse set of slots onto a dense set of keys, allowing keys to be inserted in order into an array that can subsequently be searched using binary search. Keys are stored using a common-prefix area to store any prefix shared by all the keys held in the slots with the rest of the key stored in a slot key block. The slot-key blocks are organized as contiguous blocks, each containing the same number of entries, with the slot keys block size constrained to be a power of two. Consequently, a set of slots can accommodate more keys when those keys share a longer common prefix. The original idea was to allow slot-key blocks to have any integer size, so that their capacity could increase or decrease in small increments. However, this would require substantial interpretive code whose purpose would be to decide which useful operations to perform, rather than performing those operations directly. Instead, block sizes are restricted to powers of two. This reduces the number of possible configurations from a linear to a logarithmic progression. Code for each configuration is generated separately, and a switch statement uses the current configuration number to select the appropriate code efficiently. Each configuration makes efficient use of its allocated memory by providing appropriately sized common-prefix areas, bitsets and key arrays to enable the keys to appear in ascending order. The overall memory allocated to a set of slots is determined by the largest configuration. This occurs when the the slot key block size is one, proof: larger block sizes require the same number of slot keys to store fewer keys while requiring less indexing from slots to keys and fewer data elements, thus a larger configuration number uses less memory, indeed so much so that more keys can be held in the space previously assigned to the used slots indices. Every configuration must satisfy the requirements for a usable B-tree: regardless of the configuration, a set of slots must be capable of storing at least two keys for an even set of slots or three keys for an odd set. Oddness and evenness is determined b the maximum number of keys a set of slots can hold when the common prefix area is fully used. Supporting long keys is particularly important because it allows data from individual IPv6 addresses to be further subdivided into relevant substructure. Key lengths of up to 1 KB are currently anticipated, although this design allows substantially longer keys if required.
 {final int       numberOfLogicalKeys;                                                                                  //Input: The maximum number of logical keys that can be stored in these slots when maximum use of the common prefix area is made. If this number is even it must be two or more, if odd it must be three or more
  final int            logicalKeySize;                                                                                  //Input: The length of a logical key in Java integers.  Must be a power of two. logicalKeySize-blockKeySize are held in the common prefix and the remaining blockKeySize keys in each block of slot keys. In the most basic version this parameter has the value of one giving the familiar configuration of one key per block and no common prefix area.
  final int              blockKeySize;                                                                                  // The number of integers required to store the rest of the key, outside of the common prefix area, in the slot keys. Log two of this value is known as the configuration number for the slots.
  final int             configuration;                                                                                  //Stored: log two of blockKeySize
  final int          commonPrefixSize;                                                                                  // The number of keys held in the common prefix area so that they and the keys in the slot keys blocks combine to make entire logical keys. The advantage of removing the common prefix from each key is that we can store more keys in the same amount of memory and search them more rapidly as comparisons are shorter and require less power and less silicon surface area.
  final int                      size;                                                                                  // Number of integers needed to store the entire slots in the worst case i.e. when the common prefix is full and thus the internal indexing overhead is highest
  final static int slotsPerLogicalKey = 2;                                                                              // Multiply by this factor to get the number of slots from the number of keys.  This value must be greater than one. The larger this value is the more insertion speed is favored over the number of keys that can be stored in a given amount of memory
  final BitSet        usedSlotsToKeys;                                                                                  // Bitset showing the slots in use.  There are more slots than key references so that keys  can be inserted between intervening empty slots where possible to make insertions faster. If this is not possible the slots references have to be moved or redistributed before the insertion can take place
  final BitSet               usedKeys;                                                                                  // A bitset showing the key references (and thus data references) currently in use
  final Memory.Ref      mainMemoryRef;                                                                                  // Reference to the memory containing a set of slots
  final Memory.Ref     refSlotsToKeys;                                                                                  // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
  final Memory.Ref     refKeysToSlots;                                                                                  // The slot associated with each in use key
  final Memory.Ref refUsedSlotsToKeys;                                                                                  // Bitset showing which slots are being used to map to keys
  final Memory.Ref        refUsedKeys;                                                                                  // Bitset showing which keys are in use
  final Memory.Ref            refKeys;                                                                                  // Integer array of keys in the slots. The keys are held in order in blocks but the blocks are held unordered in this array but ordered by the slot references to them
  final Memory.Ref            refData;                                                                                  // Integer array of data one data element per logical key
  final Memory.Ref   refConfiguration;                                                                                  // Log two of the number of integers stored per key outside the common prefix area
  final Memory.Ref  refSlotsKeyPrefix;                                                                                  // The common prefix of the keys in these slots. The actual length of this field is determined by the current stored configuration number (see logicalKeySize)
  final Build                   build;                                                                                  // Build details
  final Int              NumberOfKeys;                                                                                  // Number of keys as an integer constant
  final Int                KeyMaxSize;                                                                                  // Length of a logical key as an integer constant
  final Int       NumberOfSlotsToKeys;                                                                                  // Number of slots to keys as an integer constant
  final Int                        at;                                                                                  // Memory node containing slots

//D1 Construction                                                                                                       // Construct and layout the slots

  final static class Build                                                                                              // Specification of slots
   {boolean                     immediate = true;                                                                       // Immediate execution mode
    int                      numberOfLogicalKeys = 2;                                                                          // Default number of slot key integers in the slots
    int                           logicalKeySize = 1;                                                                          // Default length of a logical key in Java integers
    Memory.Ref              mainMemoryRef;                                                                              // Program memory to be used
    Program                        parent;                                                                              // Parent program if any
    Build.MemoryPositions memoryPositions;                                                                              // Offsets of fields describing this set of slots in memory
    Integer                    memorySize;                                                                              // Size of memory to acquire - used during testing when the main program is not supplying memory for us to use
    Int                                at;                                                                              // Node containing slots
    String                         atName;                                                                              // Name for a fresh copy of at, used by a node so that its location is its own variable rather than the caller
    int                            offset;                                                                              // Offset of the slots within a containing structure such as a node
    int                     configuration = 0;                                                                          // Two to the power of this number gives the number of integers needed to store a logical key outside the common prefix area
    Slots                           slots;                                                                              // Slots being copied or whose code space and memory is being reused

    Build     immediate (boolean Immediate) {immediate     = Immediate;                  return this;}
    Build  numberOfLogicalKeys (int  NumberOfKeys) {numberOfLogicalKeys  = NumberOfKeys;               return this;}
    Build       logicalKeySize (int    KeyMaxSize) {logicalKeySize       = nextPowerOfTwo(KeyMaxSize); return this;}                  // Force the maximum key size to be a power of two
    Build configuration (int Configuration) {configuration = Configuration;              return this;}
    Build        memory (Memory.Ref    Ref) {mainMemoryRef = Ref;                        return this;}
    Build        memory (int          Size) {memorySize    = Size;                       return this;}
    Build        parent (Program    Parent) {parent        = Parent;                     return this;}
    Build            at (Int            At) {at            = At;                         return this;}
    Build        atName (String     AtName) {atName        = AtName;                     return this;}
    Build        offset (int        Offset) {offset        = Offset;                     return this;}

    Build slots (Slots Slots)                                                                                           // Copy values from specified slots
     {final Slots       s = slots = Slots;
      final Slots.Build b = s.build;
             numberOfLogicalKeys = b.numberOfLogicalKeys;
                  logicalKeySize = b.logicalKeySize;
                immediate = b.immediate;
                   parent = s.program();
      return this;
     }

    Program.Build build ()                                                                                              // Create a description of the needed containing program
     {if (logicalKeySize   < 1)          stop("KeyMaxSize must be at least 1:",            logicalKeySize);             // A logical key is at least one integer long
//    if (numberOfLogicalKeys < logicalKeySize) stop("NumberOfKeys must be at least KeyMaxSize:", numberOfLogicalKeys); // The slots must be able to hold at least one whole logical key when cleared, with no common prefix
      final Program.Build   p = new Program.Build();                                                                    // Description of containing program
      final MemoryPositions s = memoryPositions = layoutMemoryOptimallyForConfiguration();                              // optimally layout for this configuration
      if (mainMemoryRef == null) p.memory(memorySize == null ? s.size : memorySize);                                    // Allocate default memory for the slots or the requested amount
      if (parent        != null) p.parent(parent);                                                                      // Parent program if supplied
      p.immediate(immediate);                                                                                           // Immediate or delayed execution
      return p;
     }

    MemoryPositions layoutMemoryOptimallyForConfiguration ()                                                            // Find the largest keyset that fits in memory
     {final MemoryPositions maxMem = new MemoryPositions(numberOfLogicalKeys, logicalKeySize, 0);                       // Maximum permitted memory allocation
      final int minKeys = 2 + numberOfLogicalKeys % 2;                                                                  // Smallest acceptable keyset
      for(int k = minKeys; k <= numberOfLogicalKeys; k += 2)                                                            // Increase keyset size until memory overflows
       {final MemoryPositions m = new MemoryPositions(k, logicalKeySize, configuration);
        if (m.size > maxMem.size)                                                                                       // This keyset exceeds the memory limit
         {if (k == minKeys) stop("Cannot fit minimum keyset into slots");                                               // Even the smallest keyset does not fit
          return new MemoryPositions(k-2, logicalKeySize, configuration);                                               // Return the preceding keyset that does fits
         }
       }
      return new MemoryPositions(numberOfLogicalKeys, logicalKeySize, configuration);                                   // The largest keyset fits
     }

    final class MemoryPositions                                                                                         // Positions of fields in memory
     {final int numberOfLogicalKeys;                                                                                    // The number of logical keys to be stored
      final int       configuration;                                                                                    // The number of integers used to hold the part of the key in the slots rather than the common prefix area
      final int      logicalKeySize;                                                                                    // The logical key size in units of java integers
      final BitSet.Build         us;                                                                                    // Bit set for used slots
      final BitSet.Build         ur;                                                                                    // Bit set for key references. The count field makes retrieving the count O(1) instead of O(N)
      final int      posSlotsToKeys;                                                                                    // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
      final int      posKeysToSlots;                                                                                    // For a indexed slot return the index of the key for that slot
      final int  posUsedSlotsToKeys;                                                                                    // For an indexed key returns the index of the slot referring to that indexed key
      final int         posUsedKeys;                                                                                    // References in use.  There are fewer references than slots to make insertions faster
      final int             posKeys;                                                                                    // Keys used in btree held unordered in this array but ordered by the slot references to them
      final int             posData;                                                                                    // Data corresponding to each logical key
      final int    posConfiguration;                                                                                    // Log two of the current size of a logical key in these slots
      final int   posSlotsKeyPrefix;                                                                                    // The common prefix of the keys in these slots
      final int                size;                                                                                    // Size of slots in memory units

      MemoryPositions(int NumberOfLogicalKeys, int KeySize, int Configuration)                                          // Layout a configuration to discover its size
       {numberOfLogicalKeys = NumberOfLogicalKeys;                                                                      // Shorten
              configuration = Configuration;                                                                            // Log two of the number of integers used to hold a key in the slots rather then the common prefix area
             logicalKeySize = KeySize;                                                                                  // Logical key size in java integers
                         us = new BitSet.Build().bitSize(numberOfSlotsToKeys());                                        // Bit set for used slots
                         ur = new BitSet.Build().bitSize(numberOfLogicalKeys()).count(true);                            // Bit set for key references. The count field makes retrieving the count O(1) instead of O(N)
             posSlotsToKeys = 0;                                                                                        // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
             posKeysToSlots = posSlotsToKeys     + numberOfSlotsToKeys();                                               // For a indexed slot return the index of the key for that slot
         posUsedSlotsToKeys = posKeysToSlots     + NumberOfLogicalKeys;                                                 // For an indexed key returns the index of the slot referring to that indexed key
                posUsedKeys = posUsedSlotsToKeys + us.units();                                                          // References in use.  There are fewer references than slots to make insertions faster
                    posKeys = posUsedKeys        + ur.units();                                                          // Keys used in btree held unordered in this array but ordered by the slot references to them
                    posData = posKeys            + NumberOfLogicalKeys*powerTwo(Configuration);                         // Data associated with each key
           posConfiguration = posData            + NumberOfLogicalKeys;                                                 // Configuration number stored as log two of the number of integers per key stored in the slot key blocks rather than the common prefix area
          posSlotsKeyPrefix = posConfiguration   + 1;                                                                   // The common prefix of the keys in these slots. The common prefix area only needs to store the integers of the logical key that cannot be stored in the slot keys block
                       size = posSlotsKeyPrefix  + KeySize - powerTwo(Configuration);                                   // Size of slots in memory units
       }

      int                size () {return memoryPositions.size;}                                                         // Memory needed for the slots
      int numberOfLogicalKeys () {return numberOfLogicalKeys;}                                                          // The number of references in the slots definition
      int numberOfSlotsToKeys () {return numberOfLogicalKeys * slotsPerLogicalKey;}                                     // Number of slots from number of keys
     }
   }

  Slots(Build Build)                                                                                                    // Create the slots
   {super(Build.build());
    build                = Build;                                                                                       // Save build details
    final Build.MemoryPositions m = build.memoryPositions;
    numberOfLogicalKeys  = m.numberOfLogicalKeys;                                                                       // Maximum number of logical keys for this configuration
    logicalKeySize       = build.logicalKeySize;                                                                        // Length of a logical key in Java integers
    configuration        = m.configuration;                                                                             // Length of a logical key in Java integers
    blockKeySize         = powerTwo(configuration);                                                                     // Number of java integers of the key held outside the common prefix area
    commonPrefixSize     = logicalKeySize - blockKeySize;                                                               // Number of java integers of the key held outside the common prefix area
    size                 = m.size;                                                                                      // Size of memory used to hold a leaf
    mainMemoryRef        = (build.mainMemoryRef != null ? build.mainMemoryRef : mainMemory.new Ref(true)).step(build.offset); // Either a reference to some memory has been supplied or create a relocatable reference to some locally allocated memory to contain the slots and their associated bits sets, stepped over any containing node mark
    refSlotsToKeys       = mainMemoryRef;                                                                               // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refKeysToSlots       = mainMemoryRef.step(m.posKeysToSlots);                                                        // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refUsedSlotsToKeys   = mainMemoryRef.step(m.posUsedSlotsToKeys);                                                    // Slots in use
    refUsedKeys          = mainMemoryRef.step(m.posUsedKeys);                                                           // References in use.  There are fewer references than slots to make insertions faster
    refKeys              = mainMemoryRef.step(m.posKeys);                                                               // Keys used in btree held unordered in this array but ordered by the slot references to them
    refData              = mainMemoryRef.step(m.posData);                                                               // Keys used in btree held unordered in this array but ordered by the slot references to them
    refConfiguration     = mainMemoryRef.step(m.posConfiguration);                                                      // Current size of a logical key in these slots
    refSlotsKeyPrefix    = mainMemoryRef.step(m.posSlotsKeyPrefix);                                                     // The common prefix of the keys in these slots
    usedSlotsToKeys      = new BitSet(m.us.memory(refUsedSlotsToKeys).parent(parentProgram));                           // Create bitsets to reference the program and memory used by this program
    usedKeys             = new BitSet(m.ur.memory(refUsedKeys)       .parent(parentProgram));                           // Bitset showing keys in use
    NumberOfKeys         = new Int("numberOfLogicalKeys",        numberOfLogicalKeys);                                  // Number of keys as an integer constant
    KeyMaxSize           = new Int("logicalKeySize",          logicalKeySize);                                          // Length of a logical key as an integer constant
    NumberOfSlotsToKeys  = new Int("numberOfSlotsToKeys", numberOfSlotsToKeys());                                       // Number of slots to keys as an integer constant
    at                   = build.atName != null ? new Int(build.atName) : build.at == null ? new Int("slots at").set(0) : build.at; // Memory area containing slots if present, copied into a fresh variable for a node
    if (build.atName != null && build.at != null) at.set(build.at);                                                     // The location of the node, if supplied
    if (build.slots  != null) mainMemory.units = build.slots.mainMemory.units;                                          // Use memory of referenced slots if supplied
    slotsCode();                                                                                                        // Generate machine code if any assembler code has been supplied
   }

  Slots(Slots Slots, Int Address, Int At)                                                                               // Create a relocatable set of slots based on the current set of slots
   {this(new Build().slots(Slots).parent(Slots.program()).memory(Slots.mainMemoryRef), Address, At);                    // A fresh build, so that relocating the slots does not overwrite the build of the containing node
   }

  private Slots(Build Build, Int Address, Int At)                                                                       // Create a relocatable set of slots from a fresh build
   {super(Build.build());
    build                = Build;                                                                                       // Save build details
    final Build.MemoryPositions m = build.memoryPositions;
    numberOfLogicalKeys  = m.numberOfLogicalKeys;                                                                       // Maximum number of slot key integers
    logicalKeySize       = build.logicalKeySize;                                                                        // Length of a logical key in Java integers
    configuration        = m.configuration;                                                                             // Length of a logical key in Java integers
    blockKeySize         = powerTwo(configuration);                                                                     // Number of java integers of the key held outside the common prefix area
    commonPrefixSize     = logicalKeySize - blockKeySize;                                                               // Number of java integers of the key held outside the common prefix area
    size                 = m.size;                                                                                      // Size of memory used to hold a leaf
    mainMemoryRef        = mainMemory.new Ref(false).step(build.offset);                                                // A new relocatable memory chain within the existing memory based at a different integer variable which can be set independently
    refSlotsToKeys       = mainMemoryRef;                                                                               // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refKeysToSlots       = mainMemoryRef.step(m.posKeysToSlots);                                                        // Slots order the keys which are stored unordered.  Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refUsedSlotsToKeys   = mainMemoryRef.step(m.posUsedSlotsToKeys);                                                    // Slots in use
    refUsedKeys          = mainMemoryRef.step(m.posUsedKeys);                                                           // References in use.  There are fewer references than slots to make insertions faster
    refKeys              = mainMemoryRef.step(m.posKeys);                                                               // Keys used in btree held unordered in this array but ordered by the slot references to them
    refData              = mainMemoryRef.step(m.posData);                                                               // Keys used in btree held unordered in this array but ordered by the slot references to them
    refConfiguration     = mainMemoryRef.step(m.posConfiguration);                                                      // Current size of a logical key in these slots
    refSlotsKeyPrefix    = mainMemoryRef.step(m.posSlotsKeyPrefix);                                                     // The common prefix of the keys in these slots
    usedSlotsToKeys      = new BitSet(m.us.memory(refUsedSlotsToKeys).parent(parentProgram));                           // Create bitsets to reference the program and memory used by this program
    usedKeys             = new BitSet(m.ur.memory(refUsedKeys)       .parent(parentProgram));                           // Bitset showing keys in use
    NumberOfKeys         = new Int("numberOfLogicalKeys", numberOfLogicalKeys);                                         // Number of keys as an integer constant
    KeyMaxSize           = new Int("logicalKeySize",      logicalKeySize);                                              // Length of a logical key as an integer constant
    NumberOfSlotsToKeys  = new Int("numberOfSlotsToKeys", numberOfSlotsToKeys());                                       // Number of slots to keys as an integer constant
    at                   = At;                                                                                          // Memory area containing slots if present
    mainMemoryRef.base.set(Address);                                                                                    // Relocate this slots description to the specified address
   }

  Slots initializeMemory ()                                                                                             // Initialize memory
   {//mainMemoryRef.clear(build.size());
    //refBlockKeySize.putInt(KeyMaxSize);                                                                               // Whole logical keys, with no common prefix yet
    return this;
   }

  int size() {return size;}                                                                                             // Size of slots in memory units

//D2 Common prefix                                                                                                      // The prefix common to every logical key in these slots, held once rather than in each block of slot keys

  Int configuration ()                                                                                                  // Current configuration of a set of slots
   {final Int s = new Int("configuration");
    new RemoteExecution(at, computables(mainMemoryRef), s)
     {void remoteExecutionBody()
       {s.set(refConfiguration.getInt());
       }
     };
    return s;
   }

  void configuration (Int Configuration)                                                                                // Set the configuration of a set of slots
   {if (immediate() && (Configuration.i() < 0 || Configuration.i() > logTwo(logicalKeySize))) stop("Configuration out of range:", Configuration);
    new RemoteExecution(at, computables(Configuration, mainMemoryRef))
     {void remoteExecutionBody()
       {refConfiguration.putInt(Configuration);
       }
     };
   }

  int slotsPrefixSize () {return logicalKeySize - blockKeySize;}                                                        // Current length of the common prefix of the keys in these slots in this configuration

  Int slotsKeyPrefix (Int Index)                                                                                        // One integer of the common prefix of the keys in these slots
   {if (immediate() && (Index.i() < 0 || Index.i() >= logicalKeySize)) stop("SlotsKeyPrefix index out of range:", Index);   // The common prefix is logicalKeySize integers long
    final Int k = new Int("slots key prefix");
    new RemoteExecution(at, computables(Index, mainMemoryRef), k)
     {void remoteExecutionBody()
       {k.set(refSlotsKeyPrefix.getInt(Index));
       }
     };
    return k;
   }

  void slotsKeyPrefix (Int Index, Int Value)                                                                            // Set one integer of the common prefix of the keys in these slots
   {if (immediate() && (Index.i() < 0 || Index.i() >= logicalKeySize)) stop("SlotsKeyPrefix index out of range:", Index);   // The common prefix is logicalKeySize integers long
    new RemoteExecution(at, computables(Index, Value, mainMemoryRef))
     {void remoteExecutionBody()
       {refSlotsKeyPrefix.putInt(Index, Value);
       }
     };
   }

  Int relocationBase ()            {                                 return mainMemoryRef.base;}                        // The variable at the base of the memory references used to define a relocatable set of slots
  Int relocationBase (Int Address) {mainMemoryRef.base.set(Address); return mainMemoryRef.base;}                        // Relocate a set of relocatable slots to a specified location in memory

  protected void slotsCode () {}                                                                                        // Override this method to provide code for testing the slots

//D2 Internal                                                                                                           // Low level internal operations on slots

  void putSlotToKeys (Int Index, Int Key)                                                                               // Set a slot to key reference and the corresponding back reference
   {refSlotsToKeys.putInt(Index, Key);                                                                                  // Set forward  reference
    refKeysToSlots.putInt(Key, Index);                                                                                  // Set backward reference
    usedSlotsToKeys.set(Index, true);                                                                                   // Set bit showing this slot reference is active
   }

  void delSlotToKeys (Int Index)                                                                                        // Delete a slot
   {final Int K = getSlotToKeyIndex(Index);                                                                             // Slot to key index
              refSlotsToKeys.putInt(Index, Zero);                                                                       // Zero forward reference
    refKeysToSlots.putInt(K,               Zero);                                                                       // Zero backward reference
    usedSlotsToKeys.set  (Index,          false);                                                                       // Make this slot reference inactive
   }

  Int physicalKeyIndex (Int Index, int Offset)                                                                          // Index of the physical key at a given offset in the block of physical keys representing one logical key, whose first physical key is at Index
   {if (Offset < 0 || Offset >= logicalKeySize) stop("Offset out of range:", Offset);                                       // The offset must lie within a logical key
    return Offset == 0 ? Index : Index.Add(Offset);                                                                     // Offset zero is the current behaviour and generates no extra code
   }

  void putKey (Int Index, Int Key) {putKey(Index, 0, Key);}                                                             // Set a key

  void putKey (Int Index, int Offset, Int Key)                                                                          // Set a key at a given offset in a block of physical keys representing one logical key
   {final Int i = physicalKeyIndex(Index, Offset);                                                                      // Physical key to set
    putKeyValue( i, Key);
    usedKeys.set(i, true);
   }

  void delKey (Int Index)                                                                                               // Clear a whole logical key: every physical key in the block starting at Index
   {if (logicalKeySize == 1) {delKey(Index, 0); return;}                                                                // An ordinary key is a block of one, so the existing code is generated unchanged
    final int l = blockKeySize;                                                                                         // Number of physical keys in the block
    for (int i : range(logicalKeySize)) {final int o = i; if (o < l) delKey(Index, o);}                                 // Clear each physical key in the block, unrolled over the maximum key length as this is called from within loops
   }

  void delKey (Int Index, int Offset)                                                                                   // Clear a key at a given offset in a block of physical keys representing one logical key
   {final Int i = physicalKeyIndex(Index, Offset);                                                                      // Physical key to clear
    putKeyValue(i, Zero);                                                                                               // Clear the key by zeroing it - this is not strictly necessary - it does make tests neater
    usedKeys.set(i, false);
   }

  Bit     getSlotToKeysInUse (Int Index)    {return usedSlotsToKeys.getBit(Index);}                                     // Check whether a slot is in use
  Int      getKeyToSlotIndex (Int Index)    {return refKeysToSlots .getInt(Index);}                                     // Index to slots from keys

  boolean getSlotToKeysInUse (int Index)    {return usedSlotsToKeys.getBitNC(Index);}                                   // Check whether a slot is in use
  int      getSlotToKeyIndex (int Index)    {return refSlotsToKeys .getInt(Index);}                                     // Index to keys from slot
  int      getKeyToSlotIndex (int Index)    {return refKeysToSlots .getInt(Index);}                                     // Index from slots to keys
  int      getKeyValue       (int Index)    {return refKeys        .getInt(Index);}                                     // Value of referenced key

  int      getSlotToKeyValue (int Index)    {return getKeyValue(getSlotToKeyIndex(Index));}                             // Value of a key via a specified slot

  Bit                   full ()             {return fullSlots();}                                                       // Are the slots full, overridden by a node to ask remotely
  Bit              fullSlots ()             {return usedKeys.full ();}                                                  // The number of bits in the bitset slots is either equal to or greater than the number of slots so we cannot rely on them being simultaneously full
//Int           numberOfLogicalKeys ()             {return NumberOfKeys;}                                               // The number of references in the slots definition
  int    numberOfSlotsToKeys ()             {return numberOfLogicalKeys<<1;}                                            // Number of slots from number of refs
  int    redistributionWidth ()             {return (int)java.lang.Math.sqrt(numberOfLogicalKeys);}                     // Redistribute if the next slot is further than this

  Bint             firstSlot ()             {return usedSlotsToKeys.firstOne();}                                        // First slot
  Bint              nextSlot (Int Pos)      {return usedSlotsToKeys.nextOne(Pos);}                                      // Next slot
  Bint              prevSlot (Int Pos)      {return usedSlotsToKeys.prevOne(Pos);}                                      // Previous slot
  Bint  locateFirstUnusedKey ()             {return usedKeys.firstZero();}                                              // Absolute position of the first unused key

  Int                   count ()            {return countSlots();}                                                      // Count the active keys in the slots, overridden by a node to label the count for the node

  Int countSlots ()                                                                                                     // The number of active keys in the slots
   {final Int c = new Int("count slots");
    new RemoteExecution(at, computables(mainMemoryRef), c)
     {void remoteExecutionBody()
       {c.set(usedKeys.count());
       }
     };
    return c;
   }

  Int countLogicalKeys ()                                                                                               // The number of logical keys in the slots, which is the number of slots in use as each slot points to the start of a block of physical keys
   {final Int c = new Int("count logical keys");
    new RemoteExecution(at, computables(mainMemoryRef), c)
     {void remoteExecutionBody()
       {c.set(usedSlotsToKeys.count());
       }
     };
    return c;
   }

  Bit empty () {return emptySlots();}                                                                                   // Are the slots empty, overridden by a node to label the result for the node

  Bit emptySlots ()                                                                                                     // All bits in the corresponding bitset are unused so the Slots must be empty
   {final Bit e = new Bit("empty slots");
    new RemoteExecution(at, computables(mainMemoryRef), e)
     {void remoteExecutionBody()
       {e.set(usedKeys.empty());
       }
     };
    return e;
   }

  Bint lastSlot ()                                                                                                      // Last occupied slot
   {final Bint l = new Bint("last");
    new RemoteExecution(at, computables(mainMemoryRef), l)
     {void remoteExecutionBody()
       {l.copy(usedSlotsToKeys.lastOne());
       }
     };
    return l;
   }

  Int getSlotToKeyIndex (Int Index)                                                                                     // Index to keys from slots
   {final Int k = new Int("Key Index");
    new RemoteExecution(at, computables(Index, mainMemoryRef), k)
     {void remoteExecutionBody()
       {k.set(refSlotsToKeys.getInt(Index));
       }
     };
    return k;
   }

  Int getSlotToKeyValue (Int Index) {return getSlotToKeyValue(Index, 0);}                                               // Value of a key via a specified slot

  Int getSlotToKeyValue (Int Index, int Offset)                                                                         // Value of a key at a given offset in the block of physical keys representing the logical key referenced by a specified slot
   {final Int k = new Int("Key");
    new RemoteExecution(at, computables(Index, mainMemoryRef), k)
     {void remoteExecutionBody()
       {k.set(getKeyValue(getSlotToKeyIndex(Index), Offset));
       }
     };
    return k;
   }

  Int getKeyValue (Int Index) {return getKeyValue(Index, 0);}                                                           // Value of referenced key

  Int getKeyValue (Int Index, int Offset)                                                                               // Value of a key at a given offset in a block of physical keys representing one logical key
   {final Int i = physicalKeyIndex(Index, Offset);                                                                      // Physical key to read
    final Int k = new Int("Key");
    new RemoteExecution(at, computables(i, mainMemoryRef), k)
     {void remoteExecutionBody()
       {k.set(refKeys.getInt(i));
       }
     };
    return k;
   }

  void putKeyValue (Int Index, Int Value) {putKeyValue(Index, 0, Value);}                                               // Set the value of a directly indexed key

  void putKeyValue (Int Index, int Offset, Int Value)                                                                   // Set the value of a key at a given offset in a block of physical keys representing one logical key
   {final Int i = physicalKeyIndex(Index, Offset);                                                                      // Physical key to set
    new RemoteExecution(at, computables(i, Value, mainMemoryRef))
     {void remoteExecutionBody()
       {refKeys.putInt(i, Value);
       }
     };
   }

  Bint indexOfFirstKey ()                                                                                               // Index of first key if there is one
   {final Bint f = firstSlot();                                                                                         // First used slot
    new If (f) {void Then() {f.set(getSlotToKeyIndex(f.i()));}};                                                        // Location of key associated with first used slot
    return f;
   }

  Bint indexOfLastKey()                                                                                                 // Index of last key if there is one
   {final Bint f = lastSlot();                                                                                          // Last used slot
    new If (f) {void Then() {f.set(getSlotToKeyIndex(f.i()));}};                                                        // Location of key associated with last used slot
    return f;
   }

  Int locateNearestFreeSlotToKey (Int Position, Bit FavorLow)                                                           // Absolute position of the nearest free slot to the indicated position.  There will always be one as there are always more slots than keys. Prev will be true if the previous free slot is closest, else false if the next free slot is closest.
   {final Slots slots = this;                                                                                           // Slots to search
    final Int       r = new Int("radius").set(0);                                                                       // Search radius
    new If (getSlotToKeysInUse(Position))                                                                               // The slot is in use as expected
     {void Then()
       {final Bint p = usedSlotsToKeys.prevZero(Position);                                                              // Prev free slot
        final Bint n = usedSlotsToKeys.nextZero(Position);                                                              // Next free slot

        new If (p.valid())                                                                                              // Previous is valid
         {void Then()
           {new If (n.valid())                                                                                          // Next is valid
             {void Then()
               {new If (FavorLow)
                 {void Then()
                   {new If (Position.Sub(p.i()).le(n.i().Sub(Position)))                                                // Favor next over previous if they are both the same distance apart
                     {void Then() {r.set(p);}                                                                           // Previous is closest
                      void Else() {r.set(n);}                                                                           // Next is closest
                     };
                   }
                  void Else()
                   {new If (Position.Sub(p.i()).lt(n.i().Sub(Position)))                                                // Favor next over previous if they are both the same distance apart
                     {void Then() {r.set(p);}                                                                           // Previous is closest
                      void Else() {r.set(n);}                                                                           // Next is closest
                     };
                   }
                 };
               }
              void Else()
               {r.set(p);
               }
             };
           }
          void Else()                                                                                                   // Previous is invalid
           {new If (n.valid())                                                                                          // Next is valid
             {void Then()
               {r.set(n);
               }
             };
           }
         };
       }
      void Else()                                                                                                       // Complain if we are handed an empty slot
       {if (immediate()) stop("Slot required to be in use but is not in use:", Position, slots);
       }
     };
    return new Int(new Int.Constant(), "radius", r);
   }

// Int locateNearestFreeSlotToKey (Int Position) {return locateNearestFreeSlotToKey(Position, new Bit().clear());}       // Locate the nearest free slot favoring a higher slot over a lower one if they are both the same  distance away

  Int allocKey ()                                                                                                       // Allocate a key
   {final Bint I = locateFirstUnusedKey();
    if (immediate() && I.notValid().b()) stop("No room for key");                                                       // No more keys slots available
    new If (I) {void Then() {usedKeys.set(I.i());}};                                                                    // Show that the key as having been allocated
    return new Int(new Int.Constant(), "allocation", I.i());
   }

  void setSlots (int...Slots)                                                                                           // Set slots for testing
   {for (int i : range(Slots.length)) putSlotToKeys(new Int(Slots[i]), new Int(i+1));
   }

  void setSlotAndKey (Int P, Int Q, Int K) {setSlotAndKey(P, Q, 0, K);}                                                 // Set a key and a slot to point to the key

  void setSlotAndKey (Int P, Int Q, int Offset, Int K)                                                                  // Set a key at a given offset in a block of physical keys representing one logical key, and a slot to point to the start of the block
   {new RemoteExecution(at, computables(P, Q, K, mainMemoryRef))
     {void remoteExecutionBody() {putSlotToKeys(P, Q); putKey(Q, Offset, K);}
     };
   }

  void deleteSlotAndKey (Int P)                                                                                         // Delete an occupied slot and its corresponding key
   {if (immediate() && !getSlotToKeysInUse(P).b()) stop("Slot not in use:", P);                                         // Slot not occupied
    final Int l = getSlotToKeyIndex(P);                                                                                 // Last slot
    delKey(getSlotToKeyIndex(P));                                                                                       // Free key assumed to exist and slots referring to it
    delSlotToKeys(P);                                                                                                   // Free key assumed to exist and slots referring to it
   }

  private void moveSlot (Bint T, Bint S, Bit Continue)                                                                  // Move a slot from source to target
   {new If (S)
     {void Then()
       {final Int q = getSlotToKeyIndex(S.i());
        delSlotToKeys(S.i());
        putSlotToKeys(T.i(), q);
        Continue.set(true);                                                                                             // Continue moving slots
       }
     };
   }

  private void moveSlot (Int T, Int S)                                                                                  // Move a slot from the specified source position to the specified target position
   {final Int k = getSlotToKeyIndex(S);                                                                                 // Index of key being moved
    final Int K = getKeyValue(k);                                                                                       // Value of key being moved
    deleteSlotAndKey(S);                                                                                                // Remove source
    setSlotAndKey(T, k, K);                                                                                             // Reinsert source at target
   }

  void moveKey (Bint T, Bint S, Bit Continue)                                                                           // Move a key from the source position to the target position
   {final Int s = getKeyToSlotIndex(S.i());                                                                             // The slot referencing the key
    final Int q = getKeyValue(S.i());                                                                                   // The value of the key
    deleteSlotAndKey(s);                                                                                                // Delete the slot and its associated key
    setSlotAndKey(s, T.i(), q);                                                                                         // Reinsert the key
    Continue.set(true);                                                                                                 // Continue moving keys
   }

  void copy (Slots Source) {mainMemoryRef.copy(Source.mainMemoryRef, size());}                                          // Copy source into this

//D3 Compact, Split and Merge                                                                                           // Compact to the left or right, redistribute and merge slots

//D4 Compact                                                                                                            // Compact slots to the left or right

  abstract class CompactData                                                                                            // Compact the data associated with a set of slots to match the keys
   {final Int source = new Int("source position");
    final Int target = new Int("target position");
    abstract void update();
    void set(Int Source, Int Target) {source.set(Source); target.set(Target);}
   }

  void  compactSlotsLeft () {compactSlots(true );}                                                                      // Compact the slots to the left hand side
  void compactSlotsRight () {compactSlots(false);}                                                                      // Compact the slots to the right hand side

  private void compactSlots (boolean Left)                                                                              // Compact the slots to the left hand side if Left, else to the right hand side
   {new RemoteExecution(at, computables(mainMemoryRef))
     {void remoteExecutionBody()
       {new If (emptySlots().flip())                                                                                    // Compact slots
         {void Then() {}                                                                                                // Nothing to compact as empty
           {new For(NumberOfKeys)                                                                                       // No need to make any more than this number of moves
             {void body(Int Index, Bit Continue)
               {final Bint s = Left ? usedSlotsToKeys.firstZero()    : usedSlotsToKeys.lastZero();                      // First empty slot from the left, or last empty slot from the right, which will be different each time
                final Bint S = Left ? usedSlotsToKeys.nextOne(s.i()) : usedSlotsToKeys.prevOne(s.i());                  // Next used slot beyond the empty slot towards the side being compacted from
                moveSlot(s, S, Continue);
               }
             };
           }
         };
       }
     };
   }

  void compactKeysLeft  (CompactData CompactData) {compactKeys(true,  CompactData);}                                    // Compact the keys to the left using as few moves as possible while allowing the caller to observe the moves made
  void compactKeysRight (CompactData CompactData) {compactKeys(false, CompactData);}                                    // Compact the keys to the right using as few moves as possible while allowing the caller to observe the moves made

  private void compactKeys (boolean Left, CompactData CompactData)                                                      // Compact the keys to the left if Left, else to the right, using as few moves as possible while allowing the caller to observe the moves made
   {new RemoteExecution(at, computables(mainMemoryRef))
     {void remoteExecutionBody()
       {new If (emptySlots().flip())                                                                                    // Keys cannot be compacted if the slots are full or empty
         {void Then()
           {new If (fullSlots().flip())                                                                                 // Keys cannot be compacted if the slots are full or empty
             {void Then()
               {new For(NumberOfKeys)                                                                                   // No need to make any more than this number of moves
                 {void body(Int Index, Bit Continue)
                   {final Bint k = Left ? usedKeys.firstZero() : usedKeys.lastZero();                                   // First empty key from the left, or last empty key from the right
                    final Bint K = Left ? usedKeys.lastOne()   : usedKeys.firstOne();                                   // Furthest used key so we get the longest possible move
                    new If (Left ? K.i().gt(k.i()) : K.i().lt(k.i()))                                                   // Compaction possible
                     {void Then()
                       {moveKey(k, K, Continue);
                        if (CompactData != null)                                                                        // Compact the data to match
                         {CompactData.set(K.i(), k.i());
                          CompactData.update();
                         }
                       }
                     };
                   }
                 };
               }
             };
           }
         };
       }
     };
   }

//D4 Redistribute                                                                                                       // Redistribute slots to leave room for nearby future insertions, ideally compacting only congested areas to the left or right rather than redistributing the entire node.

  void redistribute ()                                                                                                  // Improve insert performance by making the slots sparse while leaving the keys in their current positions
   {new RemoteExecution(at, computables(mainMemoryRef))
     {void remoteExecutionBody()
       {new If (emptySlots().flip())                                                                                    // Something to redistribute
         {void Then()                                                                                                   // Redistribute
           {final Int         N = NumberOfSlotsToKeys;                                                                  // Maximum number of slots
            final Int         R = NumberOfKeys;                                                                         // Maximum number of keys
            compactSlotsLeft();                                                                                         // Compact slots to the left so it is in a known position
            final Int         c = usedSlotsToKeys.firstZero().i();   c.name = "c";                                      // Number of slots in use
            final Int     space = N.Sub(c).div(c);               space.name = "space";                                  // Space between used slots
            final Int     cover = space.Inc().mul(c).sub(space); cover.name = "cover";                                  // Covered space from first used slot to last used slot
            final Int remainder = N.Sub(cover);              remainder.name = "remainder";                              // Uncovered remainder
            final Int         p = remainder.Down();                  p.name = "p";                                      // Start position for first used slot giving any over to end to bias slightly in favor of presorted data
            new ForCount(c)                                                                                             // Redistribute used slots
             {void body(Int Index)                                                                                      // Initialize background of slots
               {final Int s = c.Dec().sub(Index);                    s.name = "s";                                      // Index of source element to be moved
                final Int t = s.Mul(space).add(p).add(s);            t.name = "t";                                      // Index in slots of target element to be set
                final Int k = getSlotToKeyIndex(s);                  k.name = "k";                                      // Index of key being moved
                delSlotToKeys(s);                                                                                       // Delete the slot to key reference while retaining the key
                putSlotToKeys(t, k);                                                                                    // New position for slot to key
               }
             };
           }
         };
       }
     };
   }

  void redistribute (Slots Left, Slots Right)                                                                           // Redistribute the right and left hand sides of a split
   {new ForCount(new Int(2))                                                                                            // Redistribute the left and right slots.  A for loop is used so that the redistribution code is only generated once - rather than twice - once for each side
     {void body(Int Index)
       {final Int p = new Int("side");
        final Int a = new Int("at");
        new If (Index.eq(0))
         {void Then() {p.set(Left .relocationBase()); a.set(Left .at);}                                                 // Redistribute the left side
          void Else() {p.set(Right.relocationBase()); a.set(Right.at);}                                                 // Redistribute the right side
         };
        new Slots(Left, p, a).redistribute();                                                                           // Create a relocatable set of slots referencing the memory of the main program and set the base address of these slots to that of the selected set of slots
       }
     };
   }

//D4 Split                                                                                                              // Split full slots into left and right hand pieces. An even split splits the slots into two equal parts. An odd split removes the middle key and splits the remainder into two equal parts,  This is a nice symmetry in narrow slot sets but it is probably irrelevant in wide slot sets.

//D5 Even                                                                                                               // Splitting an even number of slots

  Int splitRightEven (Slots Right) {return splitEven(this, Right, "right");}                                            // Split a full set of slots that contains an even number of entries then redistribute the slots. Return the splitting key
  Int  splitLeftEven (Slots Left)  {return splitEven(Left, this,  "left" );}                                            // Split a full set of slots that contains an even number of entries, redistribute the slots. Return the splitting key

  private Int splitEven (Slots Left, Slots Right, String Direction)                                                     // Split a full set of slots that contains an even number of entries then redistribute the slots. Return the splitting key. The slots being split are whichever of Left and Right is this
   {final Int N = logicalKeySize == 1 ? countSlots() : countLogicalKeys();                                                  // Number of logical keys in use
    final Int M = N.Down();                                                                                             // Mid point
    if (immediate() && N.i() < 2) stop("Even slot set must have at least two entries to be split "+Direction);          // Minimum splittable size

    compactSlotsLeft();                                                                                                 // Compacting the source on the left will not affect the order of the keys
    if (this == Left) Right.copy(this); else Left.copy(this);                                                           // Duplicate source into the other side

    final Int sk = new Int(new Int.Constant(), "splitting key", getSlotToKeyValue(M.Dec()));                            // The splitting key is always equal to the largest element in its sub tree
    new RemoteExecution(Right.at, computables(M, Right.mainMemoryRef))
     {void remoteExecutionBody()
       {new ForCount(M)    {void body(Int Index) {Right.deleteSlot(Index);}};                                           // Clear lower half of target right slots
       }
     };

    new RemoteExecution(Left.at, computables(M, N, Left.mainMemoryRef))
     {void remoteExecutionBody()
       {new ForCount(M, N) {void body(Int Index) {Left .deleteSlot(Index);}};                                           // Clear upper half of left slots
       }
     };

    redistribute(Left, Right);                                                                                          // Redistribute the left and right slots.  A for loop is used so that the redistribution code is only generated once rather twice - once for each side

    return sk;                                                                                                          // Return splitting key
   }

//D5 Odd                                                                                                                // Splitting an odd number of slots

  Int splitRightOdd (Slots Right) {return splitOdd(this, Right, "right");}                                              // Split a full set of slots that contains an odd number of entries redistributing the slots in the source and target slots. Return the index of the splitting key
  Int  splitLeftOdd (Slots Left)  {return splitOdd(Left, this,  "left" );}                                              // Split a full set of slots that contains an odd number of entries optionally redistributing the slots in the source and target slots. Return the index of the splitting key

  private Int splitOdd (Slots Left, Slots Right, String Direction)                                                      // Split a full set of slots that contains an odd number of entries redistributing the slots in the source and target slots. Return the index of the splitting key. The slots being split are whichever of Left and Right is this
   {final Int N = new Int(new Int.Constant(), "count",             logicalKeySize == 1 ? countSlots() : countLogicalKeys());// Number of logical keys in use
    final Int M = new Int(new Int.Constant(), "midPoint",          N.Down());                                           // Mid point
    final Int R = new Int(new Int.Constant(), "right range start", M.Inc());                                            // Start of right range
    if (immediate() && N.i() < 3) stop("Odd slot set must have at least three keys to be split "+Direction);            // Minimum splittable size - this is not magic - just a fact of life

    compactSlotsLeft();                                                                                                 // Compacting the source on the left will not affect the order of the keys
    if (this == Left) Right.copy(this); else Left.copy(this);                                                           // Duplicate source into the other side

    final Int sk = new Int(new Int.Constant(), "splitting key index", getSlotToKeyIndex(M));                            // Get the index of the splitting key. The actual key can be recovered from the index.
    final Int sK = new Int(new Int.Constant(), "splitting key value", getKeyValue(sk));                                 // Value of the splitting key
    final Int[]sKs = new Int[logicalKeySize];                                                                               // Every physical key in the splitting logical key, so that the whole block can be left in position
    for (int i : range(logicalKeySize == 1 ? 0 : logicalKeySize)) sKs[i] = new Int(new Int.Constant(), "splitting key value "+i, getKeyValue(sk, i));

    new RemoteExecution(Right.at, computables(R, Right.mainMemoryRef))
     {void remoteExecutionBody()
       {new ForCount(R)    {void body(Int Index) {Right.deleteSlot(Index);}};                                           // Clear lower half of target right slots
       }
     };

    new RemoteExecution(Left.at, computables(M, N, Left.mainMemoryRef))
     {void remoteExecutionBody()
       {new ForCount(M, N) {void body(Int Index) {Left .deleteSlot(Index);}};                                           // Clear upper half of left slots
       }
     };

    if (logicalKeySize == 1) putKeyValue(sk, sK);                                                                           // Leave splitting key in position so that the returned splitting key index can still refer to it, but the slot has been marked as free so it is only valid until it is overwritten
    else for (int i : range(logicalKeySize)) putKeyValue(sk, i, sKs[i]);                                                    // Leave the whole splitting logical key in position on the same terms
    redistribute(Left, Right);                                                                                          // Redistribute the left and right slots.  A for loop is used so that the redistribution code is only generated once rather twice - once for each side
    return sk;                                                                                                          // Return the index of the splitting key
   }

//D4 Merge                                                                                                              // Merge slots

  Bit mergeFromRightEven (Slots Right) {return mergeFromRightEven(Right, null);}                                        // Merge the specified slots from the right without observing the results assuming there is enough room
  Bit mergeFromRightEven (Slots Right, CompactData CompactData) {return mergeEven(this, Right, CompactData);}           // Merge the specified slots from the right assuming there is enough room

  Bit mergeFromLeftEven (Slots Left) {return mergeFromLeftEven(Left, null);}                                            // Merge the specified slots from the left without observing the results assuming there is enough room
  Bit mergeFromLeftEven (Slots Left, CompactData CompactData) {return mergeEven(Left, this, CompactData);}              // Merge the specified slots from the left assuming there is enough room

  private Bit mergeEven (Slots Left, Slots Right, CompactData CompactData)                                              // Merge the left and right slots into whichever of them is this, assuming there is enough room
   {final Int      N = NumberOfSlotsToKeys;                                                                             // Number of slots to keys as a constant
    final Bit      r = new Bit().clear();                                                                               // Assume a merge is not possible

    if (immediate() && Left.countSlots().i() + Right.countSlots().i() > numberOfLogicalKeys)                                   // Make sure that there is enough room
     {stop("Too many keys to be inserted");
     }
    r.set(true);                                                                                                        // Able to merge
    Left .compactSlotsLeft();
    Right.compactSlotsRight();
    Left .compactKeysLeft( CompactData);
    Right.compactKeysRight(CompactData);

    if (this == Left)                                                                                                   // Merge right into left: the right keys are compacted to the right, so they are copied at their own indexes
     {new ForCount (N.Sub(Right.countSlots()), N)
       {void body(Int Index)
         {final Int k = new Int(new Int.Constant(), "right key index", Right.getSlotToKeyIndex(Index));                 // Index of key from right
          final Int K = new Int(new Int.Constant(), "right key value", Right.getKeyValue(k));                           // Value of key from right
          Left.setSlotAndKey(Index, k, K);                                                                              // Reinsert right key into left in same position
         }
       };
     }
    else                                                                                                                // Merge left into right: the left keys are compacted to the left, so they are copied at their own indexes
     {new ForCount (Left.countSlots())
       {void body(Int Index)
         {final Int k = Left.getSlotToKeyIndex(Index);                                                                  // Index of key from left
          final Int K = Left.getKeyValue(k);                                                                            // Value of key from left
          Right.setSlotAndKey(Index, k, K);                                                                             // Reinsert left key in right target
         }
       };
     }
    redistribute(Left, Right);
    return new Bit(new Bit.Constant(), "r", r);
   }

  Bit mergeFromRightOdd (Slots Right, Int Sk) {return mergeFromRightOdd(Right, Sk, null);}                              // Merge the specified slots from the right without observing the key compaction process assuming there is enough room
  Bit mergeFromRightOdd (Slots Right, Int Sk, CompactData CompactData) {return mergeOdd(this, Right, Sk, CompactData);} // Merge the specified slots from the right observing the key compaction process assuming there is enough room

  Bit mergeFromLeftOdd (Slots Left, Int Sk) {return mergeFromLeftOdd(Left, Sk, null);}                                  // Merge the specified slots from the left without observing the key compaction process assuming there is enough room
  Bit mergeFromLeftOdd (Slots Left, Int Sk, CompactData CompactData) {return mergeOdd(Left, this, Sk, CompactData);}    // Merge the specified slots from the left observing the key compaction process assuming there is enough room

  private Bit mergeOdd (Slots Left, Slots Right, Int Sk, CompactData CompactData)                                       // Merge the left and right slots into whichever of them is this and insert the splitting key, assuming there is enough room
   {final Int      N = NumberOfSlotsToKeys;                                                                             // Number of slots to keys as a constant
    final Int     lc = Left.countSlots();
    final Bit      r = new Bit().clear();                                                                               // Assume a merge is not possible

    if (immediate() && lc.i() + Right.countSlots().i() >= numberOfLogicalKeys) stop("Too many keys to be inserted");           // Make sure that there is enough room for the existing keys and the splitting key that is being added

    r.set(true);                                                                                                        // Able to merge
    Left .compactSlotsLeft();
    Right.compactSlotsRight();
    Left .compactKeysLeft( CompactData);
    Right.compactKeysRight(CompactData);

    if (this == Left)                                                                                                   // Merge right into left: the right keys are compacted to the right, so they are copied at their own indexes
     {new ForCount (N.Sub(Right.countSlots()), N)
       {void body(Int Index)
         {final Int k = Right.getSlotToKeyIndex(Index);                                                                 // Index of key from right
          final Int K = Right.getKeyValue(k);                                                                           // Value of key from right
          Left.setSlotAndKey(Index, k, K);                                                                              // Reinsert right key into left in same position
         }
       };
     }
    else                                                                                                                // Merge left into right: the left keys are compacted to the left, so they are copied at their own indexes
     {new ForCount (lc)
       {void body(Int Index)
         {final Int k = Left.getSlotToKeyIndex(Index);                                                                  // Index of key from left
          final Int K = Left.getKeyValue(k);                                                                            // Value of key from left
          Right.setSlotAndKey(Index, k, K);                                                                             // Reinsert left key in right target
         }
       };
     }

    if (this == Left) Left.setSlotAndKey(lc, lc, Sk); else Right.setSlotAndKey(lc, lc, Sk);                             // Insert splitting key
    redistribute(Left, Right);

    return new Bit(new Bit.Constant(), "r", r);
   }

//D4 Shift                                                                                                              // Shift the slots to the left/down one position or up/right one position

  void shiftUpOne (Int Position, Int Width)                                                                             // Shift up the specified slots by one position to create a free space at the specified position
   {new ForCount(Width)                                                                                                 // Move the indicated slots up one position
     {void body(Int Index)
       {final Int t = Position.Add(Width).sub(Index);                                                                   // Index of source element to be moved
        final Int s = t.Dec();                                                                                          // Index in slots of target element to be set
        moveSlot(t, s);
       }
     };
   }

  void shiftDownOne (Int Position, Int Width)                                                                           // Shift down the specified slots by one position to create a free space at the specified position. Position is at the right end of the block to be moved
   {final Slots slots = this;
    new ForCount(Width)                                                                                                 // Move the indicated slots up one position
     {void body(Int Index)
       {final Int t = Position.Sub(Width).add(Index);                                                                   // Index of source element to be moved
        final Int s = t.Inc();                                                                                          // Index in slots of target element to be set
        moveSlot(t, s);
       }
     };
   }

//D4 Stuck                                                                                                              // The bitset can be made to operate like a fixed size stack - a stuck - as long as only stuck operations are used on it 0 however not needed.

//  private String slotsAsStuck(String Message)            {return "BitSet acting as a stuck "+Message;}                // Useful component of an error message
//  private String slotsStuckAs(String Message)            {return Message+" a bitSet acting as a stuck";}              // Useful component of an error message
//  private String slotsAsStuck(String Message, Int Index) {return Message+" a bitSet acting as a stuck: "+Index;}      // Useful component of an error message
//
//  void stuckPush(Int Key)                                                                                             // Push a key onto a bitset acting as a stuck
//   {full().stop(slotsStuckAs("is full so cannot push"));
//    final Int t = usedKeys.firstZero().i();
//    getSlotToKeysInUse(t).stop(slotsAsStuck("Non stuck operation has been applied to"));
//    setSlotAndKey(t, t, Key);
//   }
//
//  Int stuckPop()                                                                                                      // Push a key onto a bitset acting as a stuck
//    {empty()              .stop(slotsAsStuck("is empty so cannot pop"));
//    final Int t = usedKeys.firstZero().i().dec();
//    final Int v = getSlotToKeyValue(t);
//    deleteSlotAndKey(t);
//    return v;
//   }
//
//  void stuckPut(Int Index, Int Key)                                                                                   // Overwrite an existing key or extend the stuck by one element if possible to accommodate a new key
//   {Index.lt(0)                   .stop(slotsAsStuck("Index cannot be less than zero when accessing", Index));
//    Index.ge(numberOfLogicalKeys())      .stop(slotsAsStuck("Index too large for put on",                    Index));
//    Index.gt(usedKeys.firstZero()).stop(slotsAsStuck("Index addressing beyond bounds of",             Index));
//    setSlotAndKey(Index, Index, Key);
//   }
//
//  Int stuckGet(Int Index)                                                                                             // Get the element at the indicated position in the bitset acting as a stuck
//   {Index.lt(0)                   .stop(slotsAsStuck("Index cannot be less than zero when accessing", Index));
//    Index.ge(usedKeys.firstZero()).stop(slotsAsStuck("Index addressing beyond bounds of",             Index));
//    return getSlotToKeyValue(Index);
//   }

//D2 High level operations                                                                                              // Find, insert, delete values in the slots

  final class Find                                                                                                      // Find result
   {final Bint slot = new Bint();                                                                                       // Slot found
    final Bit lower = new Bit(), higher = new Bit(), equal = new Bit(), empty = new Bit();                              // Position of search item relative to the slot found
    boolean insertBelow = false;                                                                                        // If true, then the key to be inserted should be inserted below the indicated slot, otherwise the insertion position will be determined at run time.  Setting this flag reduces the amount of code generated because the case where the key has to be inserted above the found key can be safely ignored
    boolean insertAbove = false;                                                                                        // If true, then the key to be inserted should be inserted above the indicated slot, otherwise the insertion position will be determined at run time.  Setting this flag reduces the amount of code generated because the case where the key has to be inserted above the found key can be safely ignored

    Find () {}                                                                                                          // Default constructor

    private Find set (Int Slot, Bit Lower, Bit Higher)                                                                  // Set a find result
     {slot .set(Slot); lower.set(Lower); higher.set(Higher);
      equal.set(lower.And(higher));
      empty.set(lower.Or (higher).flip());
      return this;
     }

    Find requestBelowNotAbove (Int Slot, boolean InsertBelow)                                                           // Set a find result to request where the insert method should insert a key in the slot  below(true) or above (false) the indicated slot
     {slot .set(Slot);
      equal.set(false);
      empty.set(false);
      if (InsertBelow) {lower.set(true);  higher.set(false); insertBelow = true;  insertAbove = false;}                 // Insist on an insert below the found key
      else             {lower.set(false); higher.set(true);  insertBelow = false; insertAbove = true; }                 // Insist on an insert above the found key
      return this;
     }

//  void copy (Find Source)                                                                                             // Copy a find result
//   {slot  .copy(Source.slot);
//    lower .set(Source.lower);
//    higher.set(Source.higher);
//    equal .set(Source.equal);
//    empty .set(Source.empty);
//   }

    Int insert (Int Key)                                                                                                // Insert a key into the slots in light of the find result and return the slot chosen. The slots are assumed to be not empty.
     {final Int  P = new Int("Slot");                                                                                   // The slot into which the key was inserted
      final Find f = this;                                                                                              // Find nearest existing key in slots
      new RemoteExecution(at, computables(slot, Key, lower, higher, equal, empty, mainMemoryRef), P)
       {void remoteExecutionBody()
         {final Bint K = usedKeys.firstZero().dup();                                                                    // Position for key in key slots
          final Int  s = new Int(f.slot.i());                                                                           // Nearest existing key slot
          final Int  p = locateNearestFreeSlotToKey(s, f.lower).dup();                                                  // Start at absolute position of nearest free slot

          if (immediate() && emptySlots().b()) stop("Insert after find requires a non empty set of slots");             // The slots must have at least one element

          final Bit rd = new Bit().clear();                                                                             // Block extends far enough up to require a redistribution to create new insertion points within it.  Might it be possible to do this locally without having to redistribute through the entire set of slots?
          new If (s.ge(p))                                                                                              // Nearest free slot is above desired insertion point
           {void Then() {rd.set(s.Sub(p).ge(redistributionWidth()));}
            void Else() {rd.set(p.Sub(s).ge(redistributionWidth()));}
           };

          new If (rd)                                                                                                   // Redistribution required
           {void Then()
             {final Int b = getSlotToKeyIndex(f.slot.i());                                                              // Index of the key before redistribution
              redistribute();                                                                                           // Redistribute slots
              final Int a = getKeyToSlotIndex(b);                                                                       // Recover new position of slot referring to the found key
              K.copy(usedKeys.firstZero());                                                                             // Position for key in key slots
              f.set(a, f.lower, f.higher);                                                                              // Locate key in redistributed slots
              s.set(f.slot.i());                                                                                        // Nearest existing key slot
              p.set(locateNearestFreeSlotToKey(s, f.lower));                                                            // Absolute position of nearest free slot
             }
           };

          new If (p.lt(s))                                                                                              // The nearest free slot is lower than nearest found key slot
           {void Then()
             {final Runnable lower = new Runnable()                                                                     // The key should be inserted below the found key
               {public void run()
                 {new If (s.Sub(p).eq(1))                                                                               // Previous slot is free so no movement required
                   {void Then()                                                                                         // Insert key immediately below nearest found key slot in an already empty slot
                     {final Bint L = usedSlotsToKeys.prevOne(p);                                                        // Previous used slot
                      final Int  l = new Int();                                                                         // Previous used slot
                      new If (L.notValid()) {void Then() {l.set(0);} void Else() {l.set(L).inc();}};                    // Last zero
                      P.set(l.add(p).down());                                                                           // Insert key in the middle zero
                     }
                    void Else()                                                                                         // Previous free slot has intervening occupied slots
                     {shiftDownOne (p.Inc(), s.Sub(p).dec());                                                           // Shift block starting one slot above lower free slot and ending one slot below nearest found key slot
                      P.set(s.Dec());                                                                                   // Insert key immediately below nearest found key slot in a slot freed by moving the previous block down one step
                     }
                   };
                 }
               };

              final Runnable upper = new Runnable()                                                                     // The key should be inserted above the found key
               {public void run()
                 {shiftDownOne(s, s.Sub(p));                                                                            // Shift block one slot up from nearest lower free slot and the nearest found key slot down one step
                  P.set(s);                                                                                             // Insert key in nearest found key slot
                 }
               };

              if      (insertBelow) {lower.run();}                                                                      // Known in advance that the key should be inserted below the found key with the nearest free slot being lower than the found key
              else if (insertAbove) {upper.run();}                                                                      // Known in advance that the key should be inserted above the found key with the nearest free slot being lower than the found key
              else                                                                                                      // Determine at runtime whether to insert above or below the found key
               {new If (f.lower)                                                                                        // Insert key lower than nearest found key slot
                 {void Then() {lower.run();}
                  void Else() {upper.run();}                                                                            // Insert above nearest found key slot
                 };
               }
             }

            void Else()                                                                                                 // The nearest free slot is higher than nearest found key slot
             {final Int S = new Int("Slot");                                                                            // Slot to insert into
              final Runnable lower = new Runnable()                                                                     // The key should be inserted below the found key
               {public void run()
                 {shiftUpOne   (s, p.Sub(s));                                                                           // Shift nearest found key and its following neighbors up one step
                  P.set(s);                                                                                             // Insert key in nearest found key slot
                 }
               };

              final Runnable upper = new Runnable()                                                                     // The key should be inserted above the found key
               {public void run()
                 {new If (p.Sub(s).eq(1))                                                                               // Next slot is free so no movement required
                   {void Then()                                                                                         // Insert key immediately above nearest found key slot in an already empty slot
                     {final Bint U = usedSlotsToKeys.nextOne(p);                                                        // Next used slot
                      final Int  u = new Int();                                                                         // Next used slot
                      new If (U.notValid()) {void Then() {u.set(numberOfSlotsToKeys());} void Else() {u.set(U);}};      // Last zero
                      P.set(u.add(p).down());                                                                           // Insert key in the middle zero
                     }
                    void Else()                                                                                         // Next free slot has intervening occupied slots
                     {final Int k = s.Inc();                                                                            // Insert at this index
                      shiftUpOne   (k, p.Sub(s).dec());                                                                 // Shift block above nearest found key slot
                      P.set(k);                                                                                         // Insert key immediately above nearest found key slot in a slot freed by moving the block above up one step
                     }
                   };
                 }
               };

              if      (insertBelow) {lower.run();}                                                                      // Known in advance that the key should be inserted below the found key
              else if (insertAbove) {upper.run();}                                                                      // Known in advance that the key should be inserted above the found key
              else                                                                                                      // Determine at runtime whether to insert the key above or below the found key
               {new If (f.higher)                                                                                       // Insert higher than nearest found key slot
                 {void Then() {upper.run();}
                  void Else() {lower.run();}
                 };
               }
             }
           };

          setSlotAndKey(P, K.i(), Key);                                                                                 // Set key in indicated slot
         }
       };

      return new Int(new Int.Constant(), "P", P);                                                                       // Slot into which the key was inserted
     }

    public String toString ()
     {return "Find(" + "slot=" + slot + ", lower=" + lower + ", higher=" + higher +
             ", equal=" + equal + ", empty=" + empty + ')';
     }

    StringBuilder print () {return new StringBuilder(""+this);}

    Find (Int Key)                                                                                                      // Find the location of the specified search key in the slots by stepping down from the top of the one tree checking first the left sub tree then the right to successively narrow the range in which the equal key should appear
     {final BitSet u = usedSlotsToKeys;

      new If (emptySlots())                                                                                             // Nothing to find if all the slots are empty
       {void Then()
         {set(Zero, new Bit().clear(), new Bit().clear());                                                              // Empty
         }
        void Else()                                                                                                     // Not empty
         {final Int p = u.topOne().dup();                                                                               // Position in ones tree - start at the top
          final Int l = u.lowOne (p).dup();                                                                             // Index of lower bound in slots - start at the slot referring to the lowest key
          final Int r = u.highOne(p).dup();                                                                             // Index of upper bound in slots - start at the slot referring to the highest key
          final Int L = getSlotToKeyValue(l).dup();                                                                     // Value of Key at lower bound of search
          final Int R = getSlotToKeyValue(r).dup();                                                                     // Value of key at upper bound of search

          new If (Key.eq(L))
           {void Then()                                                                                                 // Equal to low bound of search
             {set(l, new Bit().set(), new Bit().set());
             }
            void Else()
             {new If (Key.eq(R))                                                                                        // Equal to high bound of search
               {void Then()
                 {set(r, new Bit().set(), new Bit().set());
                 }
                void Else()
                 {new For(u.logBitSize1())                                                                              // Step down through ones tree narrowing the search range as we go
                   {void body(Int Index, Bit Continue)
                     {new If (Key.lt(L))                                                                                // Search key is less than the lower bound
                       {void Then()
                         {set(l, new Bit().set(), new Bit().clear());                                                   // Lower than the lower bound
                         }
                        void Else()                                                                                     // Search key is equal to or greater than the lower bound
                         {new If (Key.gt(R))                                                                            // Search key is greater then the upper bound
                           {void Then()
                             {set(r, new Bit().clear(), new Bit().set());                                               // Higher than the upper bound
                             }
                            void Else()                                                                                 // Search range
                             {new If (u.canGoLeftToOne(p))                                                              // Go left if possible to search first part of range if it exists
                               {void Then()
                                 {final Int lp = u.childLowOne    (p);                                                  // Upper end of left range
                                  final Int lr = u.highOne        (lp);                                                 // Index of upper end of range
                                  final Int lR = getSlotToKeyValue(lr);                                                 // Value of key at upper end of range

                                  new If (Key.eq(lR))                                                                   // Found at upper end of range
                                   {void Then()
                                     {set(lr, new Bit().set(), new Bit().set());                                        // Equals current upper end of range
                                     }
                                    void Else()                                                                         // Search new sub range
                                     {new If (Key.lt(lR))                                                               // Lower than upper bound
                                       {void Then()
                                         {p.set(lp); r.set(lr); R.set(lR);                                              // Set new upper bound of search range
                                          Continue.set();                                                               // Continue the search  with new bounds
                                         }
                                        void Else()
                                         {new If (u.canGoRightToOne(p))                                                 // Greater than anything in the left subrange so perhaps part of right hand subrange
                                           {void Then()
                                             {final Int rp = u.childHighOne   (p);                                      // Low end of right range
                                              final Int rl = u.lowOne         (rp);                                     // Index of lower end of search range
                                              final Int rL = getSlotToKeyValue(rl);                                     // Key at lower end of search range
                                              new If (Key.eq(rL))                                                       // Equal to lower bound on right
                                               {void Then()
                                                 {set(rl, new Bit().set(), new Bit().set());                            // Found equal to lower end of right sub range
                                                 }
                                                void Else()                                                             // Continue search
                                                 {new If (Key.lt(rL))                                                   // Less than the lower bound of right sub range
                                                   {void Then()
                                                     {set(rl, new Bit().set(), new Bit().clear());                      // Not found and less than low end of right
                                                     }
                                                    void Else()                                                         // Search new range
                                                     {p.set(rp); l.set(rl); L.set(rL);                                  // Somewhere in the right hand range of which we already know the upper limits
                                                      Continue.set();                                                   // Continue the search
                                                     }
                                                   };
                                                 }
                                               };
                                             }
                                           };
                                         }
                                       };
                                     }
                                   };
                                 }
                                void Else()
                                 {new If (u.canGoRightToOne(p))                                                         // Could not go left so must have gone right
                                   {void Then()
                                     {p.set(u.childHighOne(p));                                                         // Move to right sub range which has the same bounds as the parent range
                                      Continue.set();                                                                   // Continue the search
                                     }
                                   };
                                 }
                               };
                             }
                           };
                         }
                       };
                     }
                   };
                  new If (slot.notValid())                                                                              // Not found so must be inside final range
                   {void Then()
                     {set(l, new Bit().clear(), new Bit().set());
                     }
                   };
                 }
               };
             }
           };
         }
       };
     }
    Find(Int Key, Int Area)
     {new RemoteExecution(Area, computables(), slot, lower, higher, equal, empty)
       {void remoteExecutionBody()
         {new Find(Key);
         }
       };
     }
   } // Find

  final class FindGe                                                                                                    // Find the slot referencing the first key greater or equal to a search key
   {final Bint slot = new Bint();                                                                                       // Slot found  containing the first key greater than or equal to a specified key if such a key exists

    FindGe (Int Key)                                                                                                    // Find the slot referencing the first key greater or equal to a search key
     {final BitSet u = usedSlotsToKeys;

      new If (emptySlots().Flip())                                                                                      // Nothing to find if all the slots are empty
       {void Then()                                                                                                     // Not empty
         {final Int p = u.topOne();                                                                                     // Position in ones tree - start at the top
          final Int l = u.lowOne (p);                                                                                   // Index of lower bound in slots - start at the slot referring to the lowest key
          final Int r = u.highOne(p);                                                                                   // Index of upper bound in slots - start at the slot referring to the highest key
          final Int L = getSlotToKeyValue(l);                                                                           // Value of Key at lower bound of search
          final Int R = getSlotToKeyValue(r);                                                                           // Value of key at upper bound of search
          new If (Key.le(L))
           {void Then()                                                                                                 // Less than or equal to lowest key in the slots so this is the slot referring to the smallest key greater than or equal to the search key as there are no smaller keys available
             {slot.set(l);
             }
            void Else()
             {new If (Key.eq(R))                                                                                        // Equal to the greatest key in the slots so there cannot be a smaller key that is greater than or equal to the search key
               {void Then() {slot.set(r);}
                void Else()
                 {new If (Key.gt(R))                                                                                    // Greater than greatest key in the slots so there is no key in the slots that is greater then or equal to the search key
                   {void Then() {}
                    void Else()
                     {new For(u.logBitSize())                                                                           // Step down through ones tree narrowing the search range as we go
                       {void body(Int Index, Bit Continue)
                         {new If (u.canGoLeftToOne(p))                                                                  // Search the left child range if possible
                           {void Then()
                             {final Int lp = u.childLowOne    (p);                                                      // Upper end of left child range
                              final Int lr = u.highOne        (lp);                                                     // Index of upper end of left child range
                              final Int lR = getSlotToKeyValue(lr);                                                     // Value of key at upper end of left child range

                              new If (Key.eq(lR))                                                                       // Found at upper end of left child range
                               {void Then() {slot.set(lr);}                                                             // Equals current upper end of range
                                void Else()                                                                             // Search sub ranges below left child range
                                 {new If (Key.lt(lR))                                                                   // Lower than upper bound of left child
                                   {void Then() {p.set(lp); slot.set(p);}                                               // Make the left child the new parent of the search
                                    void Else() {p.set(u.childHighOne(p));}                                             // The search key is greater than the left child range, yet we know it is within the parent range, so it must be in the upper child range
                                   };
                                  Continue.set();                                                                       // Continue the search
                                 }
                               };
                             }
                            void Else()                                                                                 // No left child, but within parent range so must be in right child range
                             {p.set(u.childHighOne(p)); slot.set(p);                                                    // The search key is greater than the left child range, yet we know it is within the parent range, so it must be in the upper child range
                              Continue.set();                                                                           // Continue the search
                             }
                           };
                         }
                       };
                     }
                   };
                 }
               };
             }
           };
         }
       };
     }

    public String toString ()
     {return "FindGe(" + "slot=" + slot + ")";
     }
   } // FindGe

  final class Insert                                                                                                    // Results of an insertion
   {final Int      key = new Int ("key");                                                                               // The key being inserted
    final Bint    slot = new Bint();                                                                                    // Slot index referring to the inserted key
    final Bit inserted = new Bit("inserted");                                                                           // True if the key did not exist prior to the insertion else false

    void set (Int Key, Int Slot, boolean Inserted) {key.set(Key); slot.set(Slot); inserted.set(Inserted);}              // Record insertion result

    public String toString ()
     {final StringBuilder s = new StringBuilder();                                                                      // Print insertion result
      s.append("Insert: "+key+", "+slot+", "+inserted);
      return ""+s;
     }
   }

  Insert insert (Int Key)                                                                                               // Insert a key into slots and return the slot chosen and indicate whether this is a new key or an existing one
   {if (immediate() && usedKeys.full().b()) stop("No more space to insert key:", Key);                                  // No space left
    final Insert i = new Insert();                                                                                      // Record the insertion result
    new RemoteExecution(at, computables(Key, mainMemoryRef), i.key, i.slot, i.inserted)
     {void remoteExecutionBody()
       {new If (emptySlots())                                                                                           // Slots are empty so insert immediately in the middle
         {void Then()
           {i.set(Key, insertEmpty(Key), true);                                                                         // New key as slots are empty
           }
          void Else()                                                                                                   // Insert into a free slot while maintaining the order of the slots
           {final Find f = new Find(Key);                                                                               // Find nearest existing key in slots
            new If (f.equal)
             {void Then() {i.set(Key, f.slot.i(),    false);}                                                           // Existing key
              void Else() {i.set(Key, f.insert(Key), true);}                                                            // New key in non empty slots per find results
             };
           }
         };
       }
     };
    return i;                                                                                                           // Slot into which the key was inserted
   }

  Int insertEmpty (Int Key)                                                                                             // Insert a key into slots known to be empty and return the slot chosen
   {if (immediate() && !usedKeys.empty().b()) stop("Slots must be empty");                                              // Slots must be empty
    final Int P = NumberOfKeys;                                                                                         // Slot into which the key was inserted
    setSlotAndKey(P, Zero, Key);                                                                                        // Insert immediately in the center
    return P;                                                                                                           // Place key in first key slot
   }

  void deleteSlot (Int Slot) {deleteSlotAndKey(Slot);}                                                                  // Delete the key in a slot, named for the slot so that a leaf or branch can delete by key

//D2 Print                                                                                                              // Print the slots
// Slots    : size:  8, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
// prefix   : |   0
// positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
// slotsKeys:    1   0   3   0   0   0   0   0   0   0   0   0   0   0   0   0
// keysSlots:    0   0   0   2   0   0   0   0   0   0   0   0   0   0   0   0
// usedSlots:    X   .   X   .   .   .   .   .   .   .   .   .   .   .   .   .
// usedKeys :    .   X   .   X   .   .   .   .
// keys     :    0  11   0  22   0   0   0   0

  StringBuilder printSlots ()                                                                                           // Print the slots
   {final StringBuilder s = new StringBuilder();
    final int[]N = range(numberOfSlotsToKeys());
    final int[]R = range(numberOfLogicalKeys);
    final Int  C = countSlots();
    new I()
     {void a()
       {clearStringBuilder(s);
        final int l = logicalKeySize;                                                                                   // Logical key size
        final int c = configuration;                                                                                    // Current configuration
        final int b = blockKeySize;                                                                                     // Keys in block
        final int p = commonPrefixSize;                                                                                 // Length of common prefix
        s.append(f("Slots    : size: %2d, count: %2d", numberOfLogicalKeys, C.i));                                        // Title line
        if (c > 0) s.append(f(", logicalKeySize: %2d", l));
        if (c > 0) s.append(f(", blockKeySize: %2d",   b));
        if (p > 0) s.append(f(", prefixSize: %2d",     p));
        s.append("\n");
        if (p > 0)                                                                                                      // Print the prefix if there is one in use
         {s.append("prefix   :");
          for (int i = 0; i < p; i++) s.append(f(" %2d", refSlotsKeyPrefix.getInt(i)));
          s.append("\n");
         }
        s.append("\npositions: "); for (int i : N) s.append(f(" %3d", i));
        s.append("\nslotsKeys: "); for (int i : N) s.append(f(" %3d", getSlotToKeyIndex(i)));
        s.append("\nkeysSlots: "); for (int i : R) s.append(f(" %3d", getKeyToSlotIndex(i)));
        s.append("\nusedSlots: "); for (int i : N) s.append(          usedSlotsToKeys.getBitNC(i) ? "   X" : "   .");
        s.append("\nusedKeys : "); for (int i : R) s.append(          usedKeys       .getBitNC(i) ? "   X" : "   .");
        for(int i = p; i < p+b; ++i)
          {if (b > 1) s.append(f("\nkeys %2d  : ", i)); else s.append(f("\nkeys     : "));
           for (int j : R) s.append(f(" %3d", refKeys.getInt(i*b+j)));
          }
        s.append("\n");
       }
      boolean trace () {return false;}
     };

    return s;
   }

  public String toString () {return ""+printSlots();}                                                                   // Print the slots as a string

//D1 Tests                                                                                                              // Tests

  void testsStartHere () {super.testsStartHere();}                                                                      // Divider between code to be tested and code to drive testing

  static void test_slots (boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {putSlotToKeys(new Int(2), new Int(3));

        usedSlotsToKeys.empty().ok(false);
        usedSlotsToKeys.full().ok(false);
        putSlotToKeys(Zero, One);

        firstSlot().ok(0);
        lastSlot ().ok(2);

        putKey (One, new Int(11));
        putKey (new Int(3), new Int(22));

        final Slots s = this;
        final Slots t = new Slots(s.build.parent(s).memory(null));                                                      // Create some more memory and copy the slots into it
        t.copy(s);
        //stop(s.printSlots());
        s.check(s.printSlots(), """
Slots    : size:  8, count:  2
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    1   0   3   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   2   0   0   0   0
usedSlots:    X   .   X   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   X   .   X   .   .   .   .
keys     :    0  11   0  22   0   0   0   0
""");
        t.check(t.printSlots(), """
Slots    : size:  8, count:  2
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    1   0   3   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   2   0   0   0   0
usedSlots:    X   .   X   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   X   .   X   .   .   .   .
keys     :    0  11   0  22   0   0   0   0
""");

        s.delSlotToKeys(new Int(2));
        s.delKey       (new Int(3));
        //stop(s.printSlots());
        s.check(s.printSlots(), """
Slots    : size:  8, count:  1
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    1   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0
usedSlots:    X   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   X   .   .   .   .   .   .
keys     :    0  11   0   0   0   0   0   0
""");

        for (int i = 0, N = numberOfLogicalKeys; i < N; i++) putKey (new Int(i), new Int(i+1));                         // Empty/Full
        usedKeys.empty().ok(false);
        usedKeys.full ().ok(true);
                                                           countSlots().ok(8);
        delKey(new Int(3)); locateFirstUnusedKey().ok(3);  countSlots().ok(7);
        delKey(new Int(4)); locateFirstUnusedKey().ok(3);  countSlots().ok(6);
        delKey(new Int(2)); locateFirstUnusedKey().ok(2);  countSlots().ok(5);

        usedKeys.empty().ok(false);
        usedKeys.full ().ok(false);
        delKey(new Int(0));                                countSlots().ok(4);
        delKey(new Int(1));                                countSlots().ok(3);
        delKey(new Int(5));                                countSlots().ok(2);
        delKey(new Int(6));                                countSlots().ok(1);
        delKey(new Int(7));                                countSlots().ok(0);
        usedKeys.empty().ok(true);
        usedKeys.full ().ok(false);

        execute();
       }
     };
   }

  static void test_slots()
   {          test_slots(true);
              test_slots(false);
   }

  static void test_locateNearestFreeSlotToKey(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(16).immediate(Ex))
     {protected void slotsCode()
       {setSlots(2, 4, 5, 6, 9, 10, 12);
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size: 16, count:  0, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15  16  17  18  19  20  21  22  23  24  25  26  27  28  29  30  31
slotsKeys:    0   0   1   0   2   3   4   0   0   5   6   0   7   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   2   4   5   6   9  10  12   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   X   X   X   .   .   X   X   .   X   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
keys     :    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
""");

        locateNearestFreeSlotToKey(new Int( 2), new Bit( true)).ok( 1);
        locateNearestFreeSlotToKey(new Int( 2), new Bit().clear()).ok( 3);
        locateNearestFreeSlotToKey(new Int( 4), new Bit( true)).ok( 3);
        locateNearestFreeSlotToKey(new Int( 5), new Bit( true)).ok( 3);
        locateNearestFreeSlotToKey(new Int( 5), new Bit().clear()).ok( 7);
        locateNearestFreeSlotToKey(new Int( 6), new Bit( true)).ok( 7);
        locateNearestFreeSlotToKey(new Int( 9), new Bit( true)).ok( 8);
        locateNearestFreeSlotToKey(new Int(10), new Bit( true)).ok(11);
        locateNearestFreeSlotToKey(new Int(12), new Bit( true)).ok(11);
        locateNearestFreeSlotToKey(new Int(12), new Bit().clear()).ok(13);

        execute();
       }
     };
   }

  static void test_locateNearestFreeSlotToKey()
   {          test_locateNearestFreeSlotToKey(true);
              test_locateNearestFreeSlotToKey(false);
   }

  static void test_alloc(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(4).immediate(Ex))
     {protected void slotsCode()
       {putKey(new Int(2),  One);
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  1, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .
usedKeys :    .   .   X   .
keys     :    0   0   1   0
""");

        final Int k0 = allocKey(); putKey(k0,  new Int(2));
        final Int k1 = allocKey(); putKey(k1,  new Int(3));
        final Int k4 = allocKey(); putKey(k4,  new Int(4));
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .
usedKeys :    X   X   X   X
keys     :    2   3   1   4
""");

        execute();
       }
     };
   }

  static void test_alloc()
   {          test_alloc(true);
              test_alloc(false);
   }

  static void test_set_del_slot_key(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(4).immediate(Ex))
     {protected void slotsCode()
       {setSlotAndKey(new Int(3),  new Int(2),  One);
        setSlotAndKey(new Int(4),  new Int(3),  new Int(2));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   2   3   0   0   0
keysSlots:    0   0   3   4   0   0   0   0
usedSlots:    .   .   .   X   X   .   .   .
usedKeys :    .   .   X   X
keys     :    0   0   1   2
""");

        deleteSlot(new Int(3));
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  1, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   3   0   0   0
keysSlots:    0   0   0   4   0   0   0   0
usedSlots:    .   .   .   .   X   .   .   .
usedKeys :    .   .   .   X
keys     :    0   0   0   2
""");

        execute();
       }
     };
   }

  static void test_set_del_slot_key()
   {          test_set_del_slot_key(true);
              test_set_del_slot_key(false);
   }

  static void test_compact(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(4).immediate(Ex))
     {protected void slotsCode()
       {setSlotAndKey(new Int(2),  One,  One);
        setSlotAndKey(new Int(4),  new Int(3),  new Int(2));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   1   0   3   0   0   0
keysSlots:    0   2   0   4   0   0   0   0
usedSlots:    .   .   X   .   X   .   .   .
usedKeys :    .   X   .   X
keys     :    0   1   0   2
""");

        compactSlotsLeft();
        //stop(s);
        s.check(s.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    1   3   0   0   0   0   0   0
keysSlots:    0   0   0   1   0   0   0   0
usedSlots:    X   X   .   .   .   .   .   .
usedKeys :    .   X   .   X
keys     :    0   1   0   2
""");

        compactSlotsRight();
        //stop(s);
        s.check(s.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   1   3
keysSlots:    0   6   0   7   0   0   0   0
usedSlots:    .   .   .   .   .   .   X   X
usedKeys :    .   X   .   X
keys     :    0   1   0   2
""");

        final StringBuilder T = new StringBuilder();
        final CompactData   t = new CompactData() {void update() {new I() {void a() {T.append(source.i()+"->"+target.i()+";");} boolean trace() {return false;}};}};

        compactKeysLeft(t);
        //stop(s);}};
        ok(()->T, "3->0;");
        s.check(s.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   1   0
keysSlots:    7   6   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   X   X
usedKeys :    X   X   .   .
keys     :    2   1   0   0
""");

        final StringBuilder U = new StringBuilder();
        final CompactData   u = new CompactData() {void update() {new I() {void a() {U.append(source.i()+"->"+target.i()+";");} boolean trace() {return false;}};}};
        compactKeysRight(u);
        //stop(s);}};
        ok(()->U, "0->3;1->2;");
        s.check(s.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   2   3
keysSlots:    0   0   6   7   0   0   0   0
usedSlots:    .   .   .   .   .   .   X   X
usedKeys :    .   .   X   X
keys     :    0   0   1   2
""");

        final StringBuilder W = new StringBuilder();
        final CompactData   w = new CompactData() {void update() {new I() {void a() {W.append(source.i()+"->"+target.i()+";");} boolean trace() {return false;}};}};
        compactKeysLeft(w);
        compactSlotsLeft();
        //stop(s);}};
        ok(()->W, "3->0;2->1;");
        s.check(s.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    1   0   0   0   0   0   0   0
keysSlots:    1   0   0   0   0   0   0   0
usedSlots:    X   X   .   .   .   .   .   .
usedKeys :    X   X   .   .
keys     :    2   1   0   0
""");

        final StringBuilder X = new StringBuilder();
        final CompactData   x = new CompactData() {void update() {new I() {void a() {X.append(source.i()+"->"+target.i()+";");} boolean trace() {return false;}};}};
        compactKeysRight(x);
        compactSlotsRight();
        //stop(s);}};
        ok(()->X, "0->3;1->2;");
        s.check(s.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   2   3
keysSlots:    0   0   6   7   0   0   0   0
usedSlots:    .   .   .   .   .   .   X   X
usedKeys :    .   .   X   X
keys     :    0   0   1   2
""");
        execute();
       }
     };
   }

  static void test_compact()
   {          test_compact(true);
              test_compact(false);
   }

  static void test_redistribute(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {setSlotAndKey(new Int(2),   One,  One);
        setSlotAndKey(new Int(4),   new Int(3),  new Int(2));
        setSlotAndKey(new Int(7),   new Int(2),  new Int(3));
        setSlotAndKey(new Int(8),   new Int(4),  new Int(4));
        setSlotAndKey(new Int(12),  new Int(5),  new Int(5));
        setSlotAndKey(new Int(13),  new Int(6),  new Int(6));
        setSlotAndKey(new Int(14),  Zero,  new Int(7));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   1   0   3   0   0   2   4   0   0   0   5   6   0   0
keysSlots:   14   2   7   4   8  12  13   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   X   .   .   X   X   .   .   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :    7   1   3   2   4   5   6   0
""");

        redistribute();
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   1   0   3   0   2   0   4   0   5   0   6   0   0   0   0
keysSlots:   13   1   5   3   7   9  11   0   0   0   0   0   0   0   0   0
usedSlots:    .   X   .   X   .   X   .   X   .   X   .   X   .   X   .   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :    7   1   3   2   4   5   6   0
""");
        execute();
       }
     };
   }

  static void test_redistribute()
   {          test_redistribute(true);
              test_redistribute(false);
   }

  static void test_shift(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {setSlotAndKey(new Int(2),   One,  One);
        setSlotAndKey(new Int(4),   new Int(3),  new Int(2));
        setSlotAndKey(new Int(7),   new Int(2),  new Int(3));
        setSlotAndKey(new Int(8),   new Int(4),  new Int(4));
        setSlotAndKey(new Int(12),  new Int(5),  new Int(5));
        setSlotAndKey(new Int(13),  new Int(6),  new Int(6));
        setSlotAndKey(new Int(14),  Zero,  new Int(7));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   1   0   3   0   0   2   4   0   0   0   5   6   0   0
keysSlots:   14   2   7   4   8  12  13   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   X   .   .   X   X   .   .   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :    7   1   3   2   4   5   6   0
""");


        shiftUpOne(new Int(2), One);
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   1   3   0   0   2   4   0   0   0   5   6   0   0
keysSlots:   14   3   7   4   8  12  13   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   X   .   .   X   X   .   .   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :    7   1   3   2   4   5   6   0
""");

        shiftUpOne(new Int(3), new Int(2));
        shiftUpOne(new Int(4), new Int(2));
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   1   3   2   4   0   0   0   5   6   0   0
keysSlots:   14   5   7   6   8  12  13   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   X   X   X   X   .   .   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :    7   1   3   2   4   5   6   0
""");

        shiftDownOne(new Int(14), new Int(3));
        shiftDownOne(new Int(13), new Int(3));
        shiftDownOne(new Int(12), new Int(3));
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   1   3   2   4   5   6   0   0   0   0   0
keysSlots:   11   5   7   6   8   9  10   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   X   X   X   X   X   X   X   .   .   .   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :    7   1   3   2   4   5   6   0
""");

        execute();
       }
     };
   }

  static void test_shift()
   {          test_shift(true);
              test_shift(false);
   }

  static void test_mergeFromRightEven(boolean Ex)
   {sayCurrentTestName();
    final int N = 4;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {final Slots l = this;
        insert(new Int(2));
        insert(One);
        final Slots r = new Slots(new Build().slots(l))
         {protected void slotsCode()
           {relocationBase(new Int(l.size()));                                                                          // Relocate this set of slots to the specified address
           initializeMemory();                                                                                          // The relocated slots are new, so initialise them to whole logical keys
            final Insert i3 = insert(new Int(3)); i3.inserted.ok(true);
            final Insert i4 = insert(new Int(4)); i4.inserted.ok(true);
            final Insert j3 = insert(new Int(3)); j3.inserted.ok(false);  j3.slot.i().eq(i3.slot.i()).ok(true);
            final Insert j4 = insert(new Int(4)); j4.inserted.ok(false);  j4.slot.i().eq(i4.slot.i()).ok(true);
           }
         };
        //stop(l);
        l.check(l.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   1   0   0   0   0   0   0
keysSlots:    4   1   0   0   0   0   0   0
usedSlots:    .   X   .   .   X   .   .   .
usedKeys :    X   X   .   .
keys     :    2   1   0   0
""");
        //stop(r);
        r.check(r.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   1   0
keysSlots:    4   6   0   0   0   0   0   0
usedSlots:    .   .   .   .   X   .   X   .
usedKeys :    X   X   .   .
keys     :    3   4   0   0
""");
        l.mergeFromRightEven(r).ok(true);
        l.check(l.printSlots(), """
Slots    : size:  4, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    1   0   0   0   3   0   2   0
keysSlots:    2   0   6   4   0   0   0   0
usedSlots:    X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X
keys     :    2   1   4   3
""");
        r.check(r.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   3   0   0   0   2   0   0
keysSlots:    0   0   5   1   0   0   0   0
usedSlots:    .   X   .   .   .   X   .   .
usedKeys :    .   .   X   X
keys     :    0   0   4   3
""");
        execute();
       }
     };
   }

  static void test_mergeFromRightEven()
   {          test_mergeFromRightEven(true);
              test_mergeFromRightEven(false);
   }

  static void test_mergeFromLeftEven(boolean Ex)
   {sayCurrentTestName();
    final int N = 4;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {final Slots r = this;
        final Slots l = new Slots(new Build().slots(r));
        l.relocationBase(new Int(r.size()));                                                                            // Relocate this set of slots to the specified address
        l.initializeMemory();                                                                                           // The relocated slots are new, so initialise them to whole logical keys

        new ForCount(2)
         {void body(Int Index)
           {final Int kr = new Int("kr"), kl = new Int("kl").set(0);
            new If (Index.eq(Zero)) {void Then() {kr.set(3); kl.set(2);}};
            new If (Index.eq(One))  {void Then() {kr.set(4); kl.set(1);}};
            r.insert(kr); l.insert(kl);
           }
         };
        mergeFromLeftEven(l).ok(true);
        //stop(l);
        l.check(l.printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   1   0   0   0   0   0   0
keysSlots:    5   1   0   0   0   0   0   0
usedSlots:    .   X   .   .   .   X   .   .
usedKeys :    X   X   .   .
keys     :    2   1   0   0
""");
        //stop(r);
        r.check(r.printSlots(), """
Slots    : size:  4, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    1   0   0   0   3   0   2   0
keysSlots:    2   0   6   4   0   0   0   0
usedSlots:    X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X
keys     :    2   1   4   3
""");
        execute();
       }
     };
   }

  static void test_mergeFromLeftEven()
   {          test_mergeFromLeftEven(true);
              test_mergeFromLeftEven(false);
   }

  static void test_mergeFromRightOdd(boolean Ex)
   {sayCurrentTestName();
    final int N = 5;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {final Slots l = this;
        l.insert(new Int(2));
        l.insert(One);
        final Slots r = new Slots(new Build().slots(l))
         {protected void slotsCode()
           {relocationBase(new Int(l.size()));                                                                          // Relocate this set of slots to the specified address
           initializeMemory();                                                                                          // The relocated slots are new, so initialise them to whole logical keys
            insert(new Int(4));
            insert(new Int(5));
           }
         };
        //stop(l);
        l.check(l.printSlots(), """
Slots    : size:  5, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    0   0   1   0   0   0   0   0   0   0
keysSlots:    5   2   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   X   .   .   .   .
usedKeys :    X   X   .   .   .
keys     :    2   1   0   0   0
""");
        //stop(r);
        r.check(r.printSlots(), """
Slots    : size:  5, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    0   0   0   0   0   0   0   0   1   0
keysSlots:    5   8   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   X   .   .   X   .
usedKeys :    X   X   .   .   .
keys     :    4   5   0   0   0
""");
        l.mergeFromRightOdd(r, new Int(3)).ok(true);

        //stop(l);
        //stop(r);
        l.check(l.printSlots(), """
Slots    : size:  5, count:  5, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    1   0   0   0   2   0   4   0   3   0
keysSlots:    2   0   4   8   6   0   0   0   0   0
usedSlots:    X   .   X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X   X
keys     :    2   1   3   5   4
""");
        r.check(r.printSlots(), """
Slots    : size:  5, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    0   0   4   0   0   0   0   3   0   0
keysSlots:    0   0   0   7   2   0   0   0   0   0
usedSlots:    .   .   X   .   .   .   .   X   .   .
usedKeys :    .   .   .   X   X
keys     :    0   0   0   5   4
""");
        execute();
       }
     };
   }

  static void test_mergeFromRightOdd()
   {          test_mergeFromRightOdd(true);
              test_mergeFromRightOdd(false);
   }

  static void test_mergeFromLeftOdd(boolean Ex)
   {sayCurrentTestName();
    final int   N = 5;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {final Slots r = this;
        r.insert(new Int(4));
        r.insert(new Int(5));
        final Slots l = new Slots(new Build().slots(r))
         {protected void slotsCode()
           {relocationBase(new Int(r.size()));                                                                          // Relocate this set of slots to the specified address
           initializeMemory();                                                                                          // The relocated slots are new, so initialise them to whole logical keys
            insert(One);
            insert(new Int(2));
           }
         };
        //stop(r);
        r.check(r.printSlots(), """
Slots    : size:  5, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    0   0   0   0   0   0   0   0   1   0
keysSlots:    5   8   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   X   .   .   X   .
usedKeys :    X   X   .   .   .
keys     :    4   5   0   0   0
""");
        //stop(l);
        l.check(l.printSlots(), """
Slots    : size:  5, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    0   0   0   0   0   0   0   0   1   0
keysSlots:    5   8   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   X   .   .   X   .
usedKeys :    X   X   .   .   .
keys     :    1   2   0   0   0
""");

        r.mergeFromLeftOdd(l, new Int(3)).ok(true);

        //stop(r);
        r.check(r.printSlots(), """
Slots    : size:  5, count:  5, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9
slotsKeys:    0   0   1   0   2   0   4   0   3   0
keysSlots:    0   2   4   8   6   0   0   0   0   0
usedSlots:    X   .   X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X   X
keys     :    1   2   3   5   4
""");
        execute();
       }
     };
   }

  static void test_mergeFromLeftOdd()
   {          test_mergeFromLeftOdd(true);
              test_mergeFromLeftOdd(false);
   }

  static void test_find(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {putSlotToKeys(new Int( 0), One);
        putSlotToKeys(new Int( 2), new Int(3));
        putSlotToKeys(new Int( 4), new Int(5));
        putSlotToKeys(new Int(15), Zero);
                                                 count().ok(0);
        putKey       (new Int( 1), new Int(11)); count().ok(1);
        putKey       (new Int( 3), new Int(22)); count().ok(2);
        putKey       (new Int( 5), new Int(33)); count().ok(3);
        putKey       (new Int( 0), new Int(44)); count().ok(4);

        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    1   0   3   0   5   0   0   0   0   0   0   0   0   0   0   0
keysSlots:   15   0   0   2   0   4   0   0   0   0   0   0   0   0   0   0
usedSlots:    X   .   X   .   X   .   .   .   .   .   .   .   .   .   .   X
usedKeys :    X   X   .   X   .   X   .   .
keys     :   44  11   0  22   0  33   0   0
""");

       getSlotToKeyValue(Zero).ok(11);
       getSlotToKeyValue(new Int(2)).ok(22);
       getSlotToKeyValue(new Int(4)).ok(33);
       getSlotToKeyValue(new Int(8)).ok(44);

       //stop(s.usedSlotsToKeys);
       ok(()->s.usedSlotsToKeys, """
BitSet            0  1  2  3  4  5  6  7  8  9 10 11 12 13 14 15
   1    0   16 |  1  0  1  0  1  0  0  0  0  0  0  0  0  0  0  1
One:
   2   16    8 |  1  1  1  0  0  0  0  1
   3   24    4 |  1  1  0  1
   4   28    2 |  1  1
   5   30    1 |  1
Zero:
   1   31    8 |  0  0  0  0  0  0  0  0
   2   39    4 |  0  0  0  0
   3   43    2 |  0  0
   4   45    1 |  0
""");
        execute();
        //Update once when the number of variable is stable
        //check(new Find(new Int( 5)).print(), "Find(slot=Bint: unnamed(441) = 0, lower=Bit: unnamed(115) = true, higher=Bit: unnamed(116) = false, equal=Bit: unnamed(117) = false, empty=Bit: unnamed(118) = false)");
        //check(new Find(new Int(11)).print(), "Find(slot=Bint: unnamed(513) = 0, lower=Bit: unnamed(144) = true, higher=Bit: unnamed(145) = true, equal=Bit: unnamed(146) = true, empty=Bit: unnamed(147) = false)");
        //check(new Find(new Int(15)).print(), "Find(slot=Bint: unnamed(584) = 2, lower=Bit: unnamed(169) = true, higher=Bit: unnamed(170) = false, equal=Bit: unnamed(171) = false, empty=Bit: unnamed(172) = false)");
        //check(new Find(new Int(22)).print(), "Find(slot=Bint: unnamed(768) = 2, lower=Bit: unnamed(234) = true, higher=Bit: unnamed(235) = true, equal=Bit: unnamed(236) = true, empty=Bit: unnamed(237) = false)");
        //check(new Find(new Int(25)).print(), "Find(slot=Bint: unnamed(904) = 4, lower=Bit: unnamed(282) = true, higher=Bit: unnamed(283) = false, equal=Bit: unnamed(284) = false, empty=Bit: unnamed(285) = false)");
        //check(new Find(new Int(33)).print(), "Find(slot=Bint: unnamed(1069) = 4, lower=Bit: unnamed(339) = true, higher=Bit: unnamed(340) = true, equal=Bit: unnamed(341) = true, empty=Bit: unnamed(342) = false)");
        //check(new Find(new Int(35)).print(), "Find(slot=Bint: unnamed(1176) = 15, lower=Bit: unnamed(377) = true, higher=Bit: unnamed(378) = false, equal=Bit: unnamed(379) = false, empty=Bit: unnamed(380) = false)");
        //check(new Find(new Int(44)).print(), "Find(slot=Bint: unnamed(1316) = 15, lower=Bit: unnamed(425) = true, higher=Bit: unnamed(426) = true, equal=Bit: unnamed(427) = true, empty=Bit: unnamed(428) = false)");
        //check(new Find(new Int(45)).print(), "Find(slot=Bint: unnamed(1387) = 15, lower=Bit: unnamed(451) = false, higher=Bit: unnamed(452) = true, equal=Bit: unnamed(453) = false, empty=Bit: unnamed(454) = false)");
       }
     };
   }

  static void test_find()
   {          test_find(true);
              test_find(false);
   }

  static void test_findGe(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {putSlotToKeys(new Int( 0), One);
        putSlotToKeys(new Int( 2), new Int(3));
        putSlotToKeys(new Int( 4), new Int(5));
        putSlotToKeys(new Int(15), Zero);
                                                 count().ok(0);
        putKey       (new Int( 1), new Int(11)); count().ok(1);
        putKey       (new Int( 3), new Int(22)); count().ok(2);
        putKey       (new Int( 5), new Int(33)); count().ok(3);
        putKey       (new Int( 0), new Int(44)); count().ok(4);

        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    1   0   3   0   5   0   0   0   0   0   0   0   0   0   0   0
keysSlots:   15   0   0   2   0   4   0   0   0   0   0   0   0   0   0   0
usedSlots:    X   .   X   .   X   .   .   .   .   .   .   .   .   .   .   X
usedKeys :    X   X   .   X   .   X   .   .
keys     :   44  11   0  22   0  33   0   0
""");

       //stop(s.usedSlotsToKeys);
       ok(()->s.usedSlotsToKeys, """
BitSet            0  1  2  3  4  5  6  7  8  9 10 11 12 13 14 15
   1    0   16 |  1  0  1  0  1  0  0  0  0  0  0  0  0  0  0  1
One:
   2   16    8 |  1  1  1  0  0  0  0  1
   3   24    4 |  1  1  0  1
   4   28    2 |  1  1
   5   30    1 |  1
Zero:
   1   31    8 |  0  0  0  0  0  0  0  0
   2   39    4 |  0  0  0  0
   3   43    2 |  0  0
   4   45    1 |  0
""");

        final FindGe f_1 = new FindGe(new Int( 1)); f_1.slot.ok(0);
        final FindGe f10 = new FindGe(new Int(10)); f10.slot.ok(0);
        final FindGe f11 = new FindGe(new Int(11)); f11.slot.ok(0);
        final FindGe f12 = new FindGe(new Int(12)); f12.slot.ok(2);
        final FindGe f21 = new FindGe(new Int(21)); f21.slot.ok(2);
        final FindGe f22 = new FindGe(new Int(22)); f22.slot.ok(2);
        final FindGe f23 = new FindGe(new Int(23)); f23.slot.ok(4);
        final FindGe f32 = new FindGe(new Int(32)); f32.slot.ok(4);
        final FindGe f33 = new FindGe(new Int(33)); f33.slot.ok(4);
        final FindGe f34 = new FindGe(new Int(34)); f34.slot.ok(15);
        final FindGe f43 = new FindGe(new Int(43)); f43.slot.ok(15);
        final FindGe f44 = new FindGe(new Int(44)); f44.slot.ok(15);
        final FindGe f45 = new FindGe(new Int(45)); f45.slot.notValid().ok();

        execute();
       }
     };
   }

  static void test_findGe()
   {          test_findGe(true);
              test_findGe(false);
   }

  static void test_findRight(boolean Ex)                                                                                // Same as find but with the slots on the right
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {putSlotToKeys(new Int( 9), One);
        putSlotToKeys(new Int(11), new Int(3));
        putSlotToKeys(new Int(13), new Int(5));
        putSlotToKeys(new Int(15), Zero);
        putKey       (new Int( 1), new Int(11));
        putKey       (new Int( 3), new Int(22));
        putKey       (new Int( 5), new Int(33));
        putKey       (new Int( 0), new Int(44));

        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   1   0   3   0   5   0   0
keysSlots:   15   9   0  11   0  13   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   .   X   .   X   .   X   .   X
usedKeys :    X   X   .   X   .   X   .   .
keys     :   44  11   0  22   0  33   0   0
""");

       getSlotToKeyValue(new Int( 9)).ok(11);
       getSlotToKeyValue(new Int(11)).ok(22);
       getSlotToKeyValue(new Int(13)).ok(33);
       getSlotToKeyValue(new Int(15)).ok(44);

       //stop(s.usedSlotsToKeys);
       ok(()->s.usedSlotsToKeys, """
BitSet            0  1  2  3  4  5  6  7  8  9 10 11 12 13 14 15
   1    0   16 |  0  0  0  0  0  0  0  0  0  1  0  1  0  1  0  1
One:
   2   16    8 |  0  0  0  0  1  1  1  1
   3   24    4 |  0  0  1  1
   4   28    2 |  0  1
   5   30    1 |  1
Zero:
   1   31    8 |  0  0  0  0  0  0  0  0
   2   39    4 |  0  0  0  0
   3   43    2 |  0  0
   4   45    1 |  0
""");
        execute();
        //Update once when the number of variable is stable
        //check(new Find(new Int( 5)).print(), "Find(slot=Bint: unnamed(417) = 9, lower=Bit: unnamed(108) = true, higher=Bit: unnamed(109) = false, equal=Bit: unnamed(110) = false, empty=Bit: unnamed(111) = false)");
        //check(new Find(new Int(11)).print(), "Find(slot=Bint: unnamed(489) = 9, lower=Bit: unnamed(137) = true, higher=Bit: unnamed(138) = true, equal=Bit: unnamed(139) = true, empty=Bit: unnamed(140) = false)");
        //check(new Find(new Int(15)).print(), "Find(slot=Bint: unnamed(560) = 11, lower=Bit: unnamed(162) = true, higher=Bit: unnamed(163) = false, equal=Bit: unnamed(164) = false, empty=Bit: unnamed(165) = false)");
        //check(new Find(new Int(22)).print(), "Find(slot=Bint: unnamed(727) = 11, lower=Bit: unnamed(224) = true, higher=Bit: unnamed(225) = true, equal=Bit: unnamed(226) = true, empty=Bit: unnamed(227) = false)");
        //check(new Find(new Int(25)).print(), "Find(slot=Bint: unnamed(846) = 13, lower=Bit: unnamed(269) = true, higher=Bit: unnamed(270) = false, equal=Bit: unnamed(271) = false, empty=Bit: unnamed(272) = false)");
        //check(new Find(new Int(33)).print(), "Find(slot=Bint: unnamed(994) = 13, lower=Bit: unnamed(323) = true, higher=Bit: unnamed(324) = true, equal=Bit: unnamed(325) = true, empty=Bit: unnamed(326) = false)");
        //check(new Find(new Int(35)).print(), "Find(slot=Bint: unnamed(1142) = 15, lower=Bit: unnamed(376) = true, higher=Bit: unnamed(377) = false, equal=Bit: unnamed(378) = false, empty=Bit: unnamed(379) = false)");
        //check(new Find(new Int(44)).print(), "Find(slot=Bint: unnamed(1338) = 15, lower=Bit: unnamed(446) = true, higher=Bit: unnamed(447) = true, equal=Bit: unnamed(448) = true, empty=Bit: unnamed(449) = false)");
        //check(new Find(new Int(45)).print(), "Find(slot=Bint: unnamed(1409) = 15, lower=Bit: unnamed(472) = false, higher=Bit: unnamed(473) = true, equal=Bit: unnamed(474) = false, empty=Bit: unnamed(475) = false)");
       }
     };
   }

  static void test_findRight()
   {          test_findRight(true);
              test_findRight(false);
   }

  static void test_insert(boolean Ex)
   {sayCurrentTestName();
    final int [] keys = new int[] {14, 13, 16, 15, 18, 17, 12, 11};

    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
     {protected void slotsCode()
       {final Slots               s = this;
        final StringBuilder       t = new StringBuilder();
        final VerilogArrays.Array a = verilogArrays().new Array("keys", keys);

        new ForCount(keys.length)                                                                                       // Using this rather complex for loop reduces the amount of code generated
         {void body(Int Index)
           {final   Int k = new Int(Index);                                                                             // Convert fast index to non fast key to make array look up work with just one constant from the program counter indexed constant array

            k.S();                                                                                                      // Load index of item we want using a non fast integer
            new I()                                                                                                     // Set the key to insert
             {void        a() {k.targetInt(keys[Index.i()]); k.setValid();}
              String      v() {return intMemory().writeInt()+" <= "+a.dataRegisterName()+";";}                          // Translate index into key
              boolean trace() {return false;}
             };

            k.TW();                                                                                                     // Write target register into variable
            insert(k);
            final StringBuilder p = s.printSlots();
            new I() {void a() {t.append(p);}  boolean trace() {return false;}};
           }
         };

        check(t, """
Slots    : size:  8, count:  1, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    8   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   X   .   .   .   .   .   .   .
usedKeys :    X   .   .   .   .   .   .   .
keys     :   14   0   0   0   0   0   0   0
Slots    : size:  8, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   1   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    8   3   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   X   .   .   .   .   .   .   .
usedKeys :    X   X   .   .   .   .   .   .
keys     :   14  13   0   0   0   0   0   0
Slots    : size:  8, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   1   0   0   0   0   0   0   0   0   2   0   0   0
keysSlots:    8   3  12   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   X   .   .   .   X   .   .   .
usedKeys :    X   X   X   .   .   .   .   .
keys     :   14  13  16   0   0   0   0   0
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   1   0   0   0   0   0   0   3   0   2   0   0   0
keysSlots:    8   3  12  10   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   X   .   X   .   X   .   .   .
usedKeys :    X   X   X   X   .   .   .   .
keys     :   14  13  16  15   0   0   0   0
Slots    : size:  8, count:  5, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   1   0   0   0   0   0   0   3   0   2   0   4   0
keysSlots:    8   3  12  10  14   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X   X   .   .   .
keys     :   14  13  16  15  18   0   0   0
Slots    : size:  8, count:  6, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   1   0   0   0   0   0   0   3   0   2   5   4   0
keysSlots:    8   3  12  10  14  13   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   X   .   X   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   .   .
keys     :   14  13  16  15  18  17   0   0
Slots    : size:  8, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   6   0   1   0   0   0   0   0   0   3   0   2   5   4   0
keysSlots:    8   3  12  10  14  13   1   0   0   0   0   0   0   0   0   0
usedSlots:    .   X   .   X   .   .   .   .   X   .   X   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   X   .
keys     :   14  13  16  15  18  17  12   0
Slots    : size:  8, count:  8, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    7   6   0   1   0   0   0   0   0   0   3   0   2   5   4   0
keysSlots:    8   3  12  10  14  13   1   0   0   0   0   0   0   0   0   0
usedSlots:    X   X   .   X   .   .   .   .   X   .   X   .   X   X   X   .
usedKeys :    X   X   X   X   X   X   X   X
keys     :   14  13  16  15  18  17  12  11
""");
        execute();
       }
     };
   }

  static void test_insert()
   {          test_insert(true);
              test_insert(false);
   }

  static void test_insert2(boolean Ex)
   {sayCurrentTestName();
    final int [] keys = new int[] {11, 12, 13, 15, 16, 17, 18, 14};
    final Slots s = new Slots(new Build().numberOfLogicalKeys(keys.length).immediate(Ex))
     {protected void slotsCode()
       {final VerilogArrays.Array a = verilogArrays().new Array("keys", keys);

        new ForCount(keys.length)                                                                                       // Using this rather complex for loop reduces the amount of code generated
         {void body(Int Index)
           {final   Int k = new Int(Index);                                                                             // Non fast integer from fast integer

            k.S();                                                                                                      // Load index of item we want using a non  fast integer index
            new I()                                                                                                     // Set the key to insert
             {void        a() {k.targetInt(keys[Index.i()]); k.setValid();}
              String      v() {return intMemory().writeInt() + " <= "+a.dataRegisterName()+";";}                        // Translate index into key
              boolean trace() {return false;}
             };

            k.TW();                                                                                                     // Write key into variable
            insert(k);
           }
         };
        //stop(this);
        check(printSlots(), """
Slots    : size:  8, count:  8, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   1   0   2   7   3   0   4   0   5   0   6   0
keysSlots:    2   4   6   8  10  12  14   7   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   X   .   X   X   X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X   X   X   X   X
keys     :   11  12  13  15  16  17  18  14
""");
        execute();
       }
     };
   }

  static void test_insert2()
   {          test_insert2(true);
              test_insert2(false);
   }

  static void test_splitRightEven(boolean Ex)
   {sayCurrentTestName();
    final int N = 8;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))                                   // Plenty of memory for two sets of slots
     {protected void slotsCode()
       {insert(new Int(11));
        insert(new Int(12));
        insert(new Int(13));
        insert(new Int(15));
        insert(new Int(16));
        insert(new Int(17));
        insert(new Int(18));
        insert(new Int(14));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  8, count:  8, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   1   0   2   7   3   0   4   0   5   0   6   0
keysSlots:    2   4   6   8  10  12  14   7   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   X   .   X   X   X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X   X   X   X   X
keys     :   11  12  13  15  16  17  18  14
""");
        final Slots t = new Slots(new Build().slots(s));                                                                // Create a new set of slots sharing the code space and memory of the specified slots
        t.relocationBase(new Int(s.size()));                                                                            // Relocate this set of slots to the specified address
        t.initializeMemory();                                                                                           // The relocated slots are new, so initialise them to whole logical keys
        t.insert(new Int(11));
        s.splitRightEven(t).ok(14);
        //stop(s);
        s.check(s.printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   1   0   0   0   2   0   0   0   7   0   0
keysSlots:    1   5   9   0   0   0   0  13   0   0   0   0   0   0   0   0
usedSlots:    .   X   .   .   .   X   .   .   .   X   .   .   .   X   .   .
usedKeys :    X   X   X   .   .   .   .   X
keys     :   11  12  13   0   0   0   0  14
""");
        //stop(t);
        t.check(t.printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   3   0   0   0   4   0   0   0   5   0   0   0   6   0   0
keysSlots:    0   0   0   1   5   9  13   0   0   0   0   0   0   0   0   0
usedSlots:    .   X   .   .   .   X   .   .   .   X   .   .   .   X   .   .
usedKeys :    .   .   .   X   X   X   X   .
keys     :    0   0   0  15  16  17  18   0
""");
        execute();
       }
     };
   }

  static void test_splitRightEven()
   {          test_splitRightEven(true);
              test_splitRightEven(false);
   }

  static void test_splitLeftEven(boolean Ex)
   {sayCurrentTestName();
    final int N = 8;
    final Slots r = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(256))
     {protected void slotsCode()
       {insert(new Int(11));
        insert(new Int(12));
        insert(new Int(13));
        insert(new Int(15));
        insert(new Int(16));
        insert(new Int(17));
        insert(new Int(18));
        insert(new Int(14));
        final Slots r = this;
        //stop(r);
        r.check(r.printSlots(), """
Slots    : size:  8, count:  8, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   1   0   2   7   3   0   4   0   5   0   6   0
keysSlots:    2   4   6   8  10  12  14   7   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   X   .   X   X   X   .   X   .   X   .   X   .
usedKeys :    X   X   X   X   X   X   X   X
keys     :   11  12  13  15  16  17  18  14
""");
        final Slots l = new Slots(new Build().slots(r));
        l.relocationBase(new Int(r.size()));                                                                            // Relocate this set of slots to the specified address
        l.initializeMemory();                                                                                           // The relocated slots are new, so initialise them to whole logical keys
        l.insert(new Int(11)); l.compactSlotsRight();
debug = true;
        r.splitLeftEven(l).ok(14);
        //stop(l);
        //stop(r);
        l.check(l.printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   1   0   0   0   2   0   0   0   7   0   0
keysSlots:    1   5   9   0   0   0   0  13   0   0   0   0   0   0   0   0
usedSlots:    .   X   .   .   .   X   .   .   .   X   .   .   .   X   .   .
usedKeys :    X   X   X   .   .   .   .   X
keys     :   11  12  13   0   0   0   0  14
""");
        r.check(r.printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   3   0   0   0   4   0   0   0   5   0   0   0   6   0   0
keysSlots:    0   0   0   1   5   9  13   0   0   0   0   0   0   0   0   0
usedSlots:    .   X   .   .   .   X   .   .   .   X   .   .   .   X   .   .
usedKeys :    .   .   .   X   X   X   X   .
keys     :    0   0   0  15  16  17  18   0
""");
        execute();
       }
     };
   }

  static void test_splitLeftEven()
   {          test_splitLeftEven(true);
              test_splitLeftEven(false);
   }

  static void test_splitRightOdd(boolean Ex)
   {sayCurrentTestName();
    final int N = 7;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {insert(new Int(11));
        insert(new Int(12));
        insert(new Int(13));
        insert(new Int(15));
        insert(new Int(16));
        insert(new Int(17));
        insert(new Int(14));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  7, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   1   0   0   2   6   0   3   4   5
keysSlots:    2   5   8  11  12  13   9   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   X   .   .   X   X   .   X   X   X
usedKeys :    X   X   X   X   X   X   X
keys     :   11  12  13  15  16  17  14
""");
        final Slots t = new Slots(new Build().slots(s));
        t.relocationBase(new Int(s.size()));                                                                            // Relocate this set of slots to the specified address
        t.initializeMemory();                                                                                           // The relocated slots are new, so initialise them to whole logical keys
        t.insert(new Int(11));
        s.splitRightOdd(t).ok(6);
        //stop(s);
        s.check(s.printSlots(), """
Slots    : size:  7, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   0   1   0   0   0   2   0   0   0
keysSlots:    2   6  10   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   .   X   .   .   .   X   .   .   .
usedKeys :    X   X   X   .   .   .   .
keys     :   11  12  13   0   0   0  14
""");
        //stop(t);
        t.check(t.printSlots(), """
Slots    : size:  7, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   3   0   0   0   4   0   0   0   5   0   0   0
keysSlots:    0   0   0   2   6  10   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   .   X   .   .   .   X   .   .   .
usedKeys :    .   .   .   X   X   X   .
keys     :    0   0   0  15  16  17   0
""");
        execute();
       }
     };
   }

  static void test_splitRightOdd()
   {          test_splitRightOdd(true);
              test_splitRightOdd(false);
   }

  static void test_splitLeftOdd(boolean Ex)
   {sayCurrentTestName();
    final int N = 7;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {insert(new Int(11));
        insert(new Int(12));
        insert(new Int(13));
        insert(new Int(15));
        insert(new Int(16));
        insert(new Int(17));
        insert(new Int(14));
        final Slots r = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  7, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   1   0   0   2   6   0   3   4   5
keysSlots:    2   5   8  11  12  13   9   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   X   .   .   X   X   .   X   X   X
usedKeys :    X   X   X   X   X   X   X
keys     :   11  12  13  15  16  17  14
""");
        final Slots l = new Slots(new Build().slots(r));
        l.relocationBase(new Int(r.size()));                                                                            // Relocate this set of slots to the specified address
        l.initializeMemory();                                                                                           // The relocated slots are new, so initialise them to whole logical keys
        l.insert(new Int(11)); l.compactSlotsRight();
        r.splitLeftOdd(l).ok(6);
        //stop(t);
        //stop(s);
        l.check(l.printSlots(), """
Slots    : size:  7, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   0   1   0   0   0   2   0   0   0
keysSlots:    2   6  10   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   .   X   .   .   .   X   .   .   .
usedKeys :    X   X   X   .   .   .   .
keys     :   11  12  13   0   0   0   0
""");
        r.check(r.printSlots(), """
Slots    : size:  7, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   3   0   0   0   4   0   0   0   5   0   0   0
keysSlots:    0   0   0   2   6  10   0   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   .   X   .   .   .   X   .   .   .
usedKeys :    .   .   .   X   X   X   .
keys     :    0   0   0  15  16  17  14
""");
        execute();
       }
     };
   }

  static void test_splitLeftOdd()
   {          test_splitLeftOdd(true);
              test_splitLeftOdd(false);
   }

  static void test_clear(boolean Ex)
   {sayCurrentTestName();
    final int N = 7;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {insert(new Int(11));
        insert(new Int(12));
        insert(new Int(13));
        insert(new Int(15));
        insert(new Int(16));
        insert(new Int(17));
        insert(new Int(14));
        final Slots s = this;
        //stop(s);
        check(printSlots(), """
Slots    : size:  7, count:  7, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   1   0   0   2   6   0   3   4   5
keysSlots:    2   5   8  11  12  13   9   0   0   0   0   0   0   0
usedSlots:    .   .   X   .   .   X   .   .   X   X   .   X   X   X
usedKeys :    X   X   X   X   X   X   X
keys     :   11  12  13  15  16  17  14
""");
        initializeMemory();
        //stop(s);
        check(printSlots(), """
Slots    : size:  7, count:  0, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   .   .   .   .   .   .
keys     :    0   0   0   0   0   0   0
""");

        execute();
       }
     };
   }

  static void test_clear()
   {          test_clear(true);
              test_clear(false);
   }

//  static void test_stuck(boolean Ex)
//   {sayCurrentTestName();
//    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).immediate(Ex))
//     {protected void slotsCode()
//       {initializeMemory();
//        stuckPush(new Int(11));
//        stuckPush(new Int(22));
//        stuckPush(new Int(33));
//        stuckPush(new Int(44));
//        stuckPut (One, new Int(2));
//        stuckPut (new Int(3), new Int(4));
//        stuckGet (Zero).ok(11);
//        stuckGet (One).ok(2);
//        stuckGet (new Int(2)).ok(33);
//        stuckGet (new Int(3)).ok(4);
//        stuckPop ().ok(4);
//        stuckPop ().ok(33);
//        stuckPop ().ok(2);
//        stuckPop ().ok(11);
//        execute();
//       }
//     };
//   }
//
//  static void test_stuck()
//   {          test_stuck(true);
//              test_stuck(false);
//   }

  static void test_insertKnown(boolean Ex)
   {sayCurrentTestName();
    final int N = 7;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex))
     {protected void slotsCode()
       {final Slots s = this;
        insertEmpty(new Int(4)).ok(7);
        //stop(s);
        check(printSlots(), """
Slots    : size:  7, count:  1, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    7   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   X   .   .   .   .   .   .
usedKeys :    X   .   .   .   .   .   .
keys     :    4   0   0   0   0   0   0
""");
        final Find f = new Find().requestBelowNotAbove(new Int(7), true);  f.insert(new Int(2));
        final Find F = new Find().requestBelowNotAbove(new Int(7), false); F.insert(new Int(6));
        //stop(s);
        check(printSlots(), """
Slots    : size:  7, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13
slotsKeys:    0   0   0   1   0   0   0   0   0   0   0   2   0   0
keysSlots:    7   3  11   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   X   .   .   .   X   .   .
usedKeys :    X   X   X   .   .   .   .
keys     :    4   2   6   0   0   0   0
""");
        execute();
       }
     };
   }

  static void test_insertKnown()
   {          test_insertKnown(true);
              test_insertKnown(false);
   }

  static void test_delete(boolean Ex)
   {sayCurrentTestName();
    final int N = 4;
    final Slots s = new Slots(new Build().numberOfLogicalKeys(N).immediate(Ex))
     {protected void slotsCode()
       {final Slots s = this;
                            count().ok(0);
        insert(new Int(4)); count().ok(1);
        insert(new Int(2)); count().ok(2);
        insert(new Int(3)); count().ok(3);
        insert(One); count().ok(4);
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  4, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    3   1   2   0   0   0   0   0
keysSlots:    4   1   2   0   0   0   0   0
usedSlots:    X   X   X   .   X   .   .   .
usedKeys :    X   X   X   X
keys     :    4   2   3   1
""");
        indexOfFirstKey().ok(3);
        indexOfLastKey ().ok(0);

        deleteSlot(new Int(2)); count().ok(3);
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  3, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    3   1   0   0   0   0   0   0
keysSlots:    4   1   0   0   0   0   0   0
usedSlots:    X   X   .   .   X   .   .   .
usedKeys :    X   X   .   X
keys     :    4   2   0   1
""");

        deleteSlot(One); count().ok(2);
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  2, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    3   0   0   0   0   0   0   0
keysSlots:    4   0   0   0   0   0   0   0
usedSlots:    X   .   .   .   X   .   .   .
usedKeys :    X   .   .   X
keys     :    4   0   0   1
""");
        indexOfFirstKey().ok(3);
        indexOfLastKey ().ok(0);

        deleteSlot(Zero); count().ok(1);
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  1, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   0   0
keysSlots:    4   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   X   .   .   .
usedKeys :    X   .   .   .
keys     :    4   0   0   0
""");
        indexOfFirstKey().ok(0);
        indexOfLastKey ().ok(0);

        deleteSlot(new Int(4)); count().ok(0);
        //stop(s);
        check(printSlots(), """
Slots    : size:  4, count:  0, logicalKeySize:  1, blockKeySize:  1, prefixSize:  0
prefix   : |   0
positions:    0   1   2   3   4   5   6   7
slotsKeys:    0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .
usedKeys :    .   .   .   .
keys     :    0   0   0   0
""");

        indexOfFirstKey().notValid();
        indexOfLastKey ().notValid();

        execute();
       }
     };
   }

  static void test_delete()
   {          test_delete(true);
              test_delete(false);
   }

  static void test_keyPrefix(boolean Ex)
   {sayCurrentTestName();
    final Slots s = new Slots(new Build().numberOfLogicalKeys(8).logicalKeySize(4).immediate(Ex).memory(1024))
     {protected void slotsCode()
       {//blockKeySize.ok(4);                                                                                         // Clearing initialises whole logical keys, occupying blocks of four slot key integers
        //slotsPrefixSize().ok(0);                                                                                        // With no common prefix yet
        slotsKeyPrefix(Zero,        new Int(11));
        slotsKeyPrefix(One,         new Int(22));
        slotsKeyPrefix(new Int(2),  new Int(33));
        slotsKeyPrefix(new Int(3),  new Int(44));
        check(printSlots(), """
Slots    : size:  8, count:  0, logicalKeySize:  4, blockKeySize:  4, prefixSize:  0
prefix   : |  11  22  33  44
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   .   .   .   .   .   .   .
keys     :    0   0   0   0   0   0   0   0
""");
        //blockKeySize(One);                                                                                            // Three of the four integers of each logical key are in the common prefix, leaving one slot key integer per logical key
        check(printSlots(), """
Slots    : size:  8, count:  0, logicalKeySize:  4, blockKeySize:  1, prefixSize:  3
prefix   :  11  22  33 |  44
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   .   .   .   .   .   .   .
keys     :    0   0   0   0   0   0   0   0
""");
        final Slots s = this;
        final Slots t = new Slots(new Build().slots(s).parent(s).memory(null));                                         // Copy the slots, prefix included, into some more memory
        t.copy(s);
        check(t.printSlots(), """
Slots    : size:  8, count:  0, logicalKeySize:  4, blockKeySize:  1, prefixSize:  3
prefix   :  11  22  33 |  44
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    .   .   .   .   .   .   .   .
keys     :    0   0   0   0   0   0   0   0
""");

        //blockKeySize(new Int(2));                                                                                     // Two integers in the common prefix, two in each block of physical keys
        putKey(Zero,       0, new Int(101));                                                                            // First logical key, in the block starting at physical key 0
        putKey(Zero,       1, new Int(102));
        putKey(new Int(2), 0, new Int(201));                                                                            // Second logical key, in the block starting at physical key 2
        putKey(new Int(2), 1, new Int(202));
        check(t.printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  4, blockKeySize:  2, prefixSize:  2
prefix   :  11  22 |  33  44
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   0   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    X   x   X   x   .   .   .   .
keys     :  101 102 201 202   0   0   0   0
""");
        getKeyValue(Zero,       0).ok(101);
        getKeyValue(Zero,       1).ok(102);
        getKeyValue(new Int(2), 1).ok(202);
        putSlotToKeys(Zero, Zero);                                                                                      // Slot 0 points to the start of the first block
        putSlotToKeys(new Int(2), new Int(2));                                                                          // Slot 0 points to the start of the first block
        getSlotToKeyValue(Zero, 1).ok(102);                                                                             // The second physical key of the logical key in slot 0
        check(printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  4, blockKeySize:  2, prefixSize:  2
prefix   :  11  22 |  33  44
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   2   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   2   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    X   .   X   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    X   x   X   x   .   .   .   .
keys     :  101 102 201 202   0   0   0   0
""");
        delKey(Zero, 1);                                                                                                // Remove the second physical key of the first logical key
        getKeyValue(Zero, 1).ok(0);
        delKey(new Int(2));                                                                                             // Remove the whole second logical key, both physical keys at once
        getKeyValue(new Int(2), 0).ok(0);
        getKeyValue(new Int(2), 1).ok(0);
        check(printSlots(), """
Slots    : size:  8, count:  1, logicalKeySize:  4, blockKeySize:  2, prefixSize:  2
prefix   :  11  22 |  33  44
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   2   0   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   2   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    X   .   X   .   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    X   .   .   .   .   .   .   .
keys     :  101   0   0   0   0   0   0   0
""");
        execute();
       }
     };
   }

  static void test_keyPrefix()
   {          test_keyPrefix(true);
              test_keyPrefix(false);
   }

  static void test_keyPrefixSplitRightEven(boolean Ex)
   {sayCurrentTestName();
    final Slots u = new Slots(new Build().numberOfLogicalKeys(8).logicalKeySize(2).immediate(Ex).memory(1024))                     // Four logical keys of two physical keys each, chosen so that a split can extend the prefix on the left but not on the right
     {protected void slotsCode()
       {//blockKeySize() .ok(2);
        //slotsPrefixSize().ok(0);

        setSlotAndKey(Zero,       Zero,       0, new Int(10));  putKey(Zero,       1, new Int(1));
        setSlotAndKey(One,        new Int(2), 0, new Int(10));  putKey(new Int(2), 1, new Int(2));
        setSlotAndKey(new Int(2), new Int(4), 0, new Int(20));  putKey(new Int(4), 1, new Int(1));
        setSlotAndKey(new Int(3), new Int(6), 0, new Int(30));  putKey(new Int(6), 1, new Int(2));

        check(printSlots(), """
Slots    : size:  8, count:  8, logicalKeySize:  2, blockKeySize:  2, prefixSize:  0
prefix   : |   0   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   2   4   6   0   0   0   0   0   0   0   0   0   0   0   0
keysSlots:    0   0   1   0   2   0   3   0   0   0   0   0   0   0   0   0
usedSlots:    X   X   X   X   .   .   .   .   .   .   .   .   .   .   .   .
usedKeys :    X   x   X   x   X   x   X   x
keys     :   10   1  10   2  20   1  30   2
""");
        final Slots left  = this;                                                                                       // The left hand side of the split, retaining the first two logical keys
        final Slots right = new Slots(new Build().slots(left));                                                         // The right hand side of the split, retaining the last two logical keys
        right.relocationBase(new Int(left.size()));                                                                     // Relocate the right hand side beyond the left hand side in their shared memory
        splitRightEven(right).ok(10);                                                                                   // Split the four logical keys into two pairs, returning the first physical key of the largest logical key on the left

        left. getSlotToKeyValue(new Int(3), 0).eq(left. getSlotToKeyValue(new Int(11), 0)).ok(true);                    // The left hand first physical keys agree, so the prefix can be extended there
        right.getSlotToKeyValue(new Int(3), 0).eq(right.getSlotToKeyValue(new Int(11), 0)).ok(false);                   // The right hand first physical keys disagree, so the prefix cannot be extended there

        check(printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  2, blockKeySize:  2, prefixSize:  0
prefix   : |   0   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   0   0   0   0   0   0   0   0   2   0   0   0   0
keysSlots:    3   0  11   0   0   0   0   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   .   .   .   X   .   .   .   .
usedKeys :    X   x   X   x   .   .   .   .
keys     :   10   1  10   2   0   0   0   0
""");
        right.check(right.printSlots(), """
Slots    : size:  8, count:  4, logicalKeySize:  2, blockKeySize:  2, prefixSize:  0
prefix   : |   0   0
positions:    0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15
slotsKeys:    0   0   0   4   0   0   0   0   0   0   0   6   0   0   0   0
keysSlots:    0   0   0   0   3   0  11   0   0   0   0   0   0   0   0   0
usedSlots:    .   .   .   X   .   .   .   .   .   .   .   X   .   .   .   .
usedKeys :    .   .   .   .   X   x   X   x
keys     :    0   0   0   0  20   1  30   2
""");
        execute();
       }
     };
   }

  static void test_keyPrefixSplitRightEven()
   {          test_keyPrefixSplitRightEven(true);
              test_keyPrefixSplitRightEven(false);
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) test_slots();
    if (runTest( 2)) test_locateNearestFreeSlotToKey();
    if (runTest( 3)) test_alloc();
    if (runTest( 4)) test_set_del_slot_key();
    if (runTest( 5)) test_compact();
    if (runTest( 6)) test_redistribute();
    if (runTest( 7)) test_shift();
    if (runTest( 8)) test_mergeFromRightEven();
    if (runTest( 9)) test_mergeFromLeftEven();
    if (runTest(10)) test_mergeFromRightOdd();
    if (runTest(11)) test_mergeFromLeftOdd();
    if (runTest(12)) test_find();
    if (runTest(13)) test_findGe();
    if (runTest(14)) test_findRight();
    if (runTest(15)) test_insert();
    if (runTest(16)) test_insert2();
    if (runTest(17)) test_splitRightEven();                                                                             // 423,883
    if (runTest(18)) test_splitLeftEven();
    if (runTest(29)) test_splitRightOdd();
    if (runTest(20)) test_splitLeftOdd();
    if (runTest(21)) test_clear();
    if (runTest(22)) test_insertKnown();
    if (runTest(23)) test_delete();
    if (runTest(24)) test_keyPrefix();
    if (runTest(25)) test_keyPrefixSplitRightEven();
//  test_stuck();
   }

  static void newTests()                                                                                                // Tests being worked on
   {//oldTests();
    test_slots(true);
   }

// perl -M"MakeWithPerl" -e"MakeWithPerl::makeWithPerl" -I/home/phil/perl/cpan/MakeWithPerl/lib -- --run  "/home/phil/btreeList/Slots.java" --javaHome "/home/phil/btreeList"
  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {deleteAllFilesInVerilogTestsFolder();                                                                             // Delete generated Verilog files created by a prior run of the current test
      if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      if (coverageAnalysis && github_action) coverageAnalysis(12);                                                      // Coverage analysis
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
