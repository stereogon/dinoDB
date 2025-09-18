package org.dinodb.storage;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.BitSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Bloom filter implementation for fast key existence checks */
public class BloomFilter {
  private static final Logger logger = LoggerFactory.getLogger(BloomFilter.class);

  private final BitSet bitSet;
  private final int bitSetSize;
  private final int numberOfHashFunctions;
  private final int expectedNumberOfElements;
  private int actualNumberOfElements;

  // Hash functions
  private final MessageDigest md5;
  private final MessageDigest sha1;

  public BloomFilter(int expectedNumberOfElements, double falsePositiveRate) {
    this.expectedNumberOfElements = expectedNumberOfElements;
    this.actualNumberOfElements = 0;

    // Calculate optimal bit set size
    this.bitSetSize = calculateBitSetSize(expectedNumberOfElements, falsePositiveRate);
    this.bitSet = new BitSet(bitSetSize);

    // Calculate optimal number of hash functions
    this.numberOfHashFunctions =
        calculateNumberOfHashFunctions(expectedNumberOfElements, bitSetSize);

    try {
      this.md5 = MessageDigest.getInstance("MD5");
      this.sha1 = MessageDigest.getInstance("SHA-1");
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("Hash algorithms not available", e);
    }

    logger.debug(
        "BloomFilter created: bitSetSize={}, hashFunctions={}, expectedElements={}",
        bitSetSize,
        numberOfHashFunctions,
        expectedNumberOfElements);
  }

  /** Create bloom filter from existing data */
  public BloomFilter(
      BitSet bitSet,
      int bitSetSize,
      int numberOfHashFunctions,
      int expectedNumberOfElements,
      int actualNumberOfElements) {
    this.bitSet = bitSet;
    this.bitSetSize = bitSetSize;
    this.numberOfHashFunctions = numberOfHashFunctions;
    this.expectedNumberOfElements = expectedNumberOfElements;
    this.actualNumberOfElements = actualNumberOfElements;

    try {
      this.md5 = MessageDigest.getInstance("MD5");
      this.sha1 = MessageDigest.getInstance("SHA-1");
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("Hash algorithms not available", e);
    }
  }

  /** Add a key to the bloom filter */
  public void add(String key) {
    byte[] keyBytes = key.getBytes();

    for (int i = 0; i < numberOfHashFunctions; i++) {
      int hash = getHash(keyBytes, i);
      int index = Math.abs(hash % bitSetSize);
      bitSet.set(index);
    }

    actualNumberOfElements++;
  }

  /**
   * Check if a key might be in the bloom filter
   *
   * @return true if key might be present, false if definitely not present
   */
  public boolean mightContain(String key) {
    byte[] keyBytes = key.getBytes();

    for (int i = 0; i < numberOfHashFunctions; i++) {
      int hash = getHash(keyBytes, i);
      int index = Math.abs(hash % bitSetSize);

      if (!bitSet.get(index)) {
        return false; // Definitely not present
      }
    }

    return true; // Might be present
  }

  /** Get hash for a key using different hash functions */
  private int getHash(byte[] keyBytes, int hashFunctionIndex) {
    // Create a unique seed for each hash function
    byte[] seed = new byte[keyBytes.length + 4];
    System.arraycopy(keyBytes, 0, seed, 0, keyBytes.length);

    // Add hash function index as seed
    seed[seed.length - 4] = (byte) (hashFunctionIndex >>> 24);
    seed[seed.length - 3] = (byte) (hashFunctionIndex >>> 16);
    seed[seed.length - 2] = (byte) (hashFunctionIndex >>> 8);
    seed[seed.length - 1] = (byte) hashFunctionIndex;

    // Use different hash algorithms based on index
    MessageDigest digest;
    if (hashFunctionIndex % 2 == 0) {
      digest = md5;
    } else {
      digest = sha1;
    }

    byte[] hashBytes = digest.digest(seed);

    // Convert to int
    int hash = 0;
    for (int i = 0; i < Math.min(4, hashBytes.length); i++) {
      hash = (hash << 8) | (hashBytes[i] & 0xFF);
    }

    return hash;
  }

  /** Calculate optimal bit set size */
  private int calculateBitSetSize(int expectedElements, double falsePositiveRate) {
    if (falsePositiveRate <= 0 || falsePositiveRate >= 1) {
      throw new IllegalArgumentException("False positive rate must be between 0 and 1");
    }

    // m = -(n * ln(p)) / (ln(2)^2)
    double m = -(expectedElements * Math.log(falsePositiveRate)) / (Math.log(2) * Math.log(2));
    return (int) Math.ceil(m);
  }

  /** Calculate optimal number of hash functions */
  private int calculateNumberOfHashFunctions(int expectedElements, int bitSetSize) {
    // k = (m/n) * ln(2)
    double k = (bitSetSize / (double) expectedElements) * Math.log(2);
    return Math.max(1, (int) Math.round(k));
  }

  /** Get the current false positive rate */
  public double getCurrentFalsePositiveRate() {
    if (actualNumberOfElements == 0) {
      return 0.0;
    }

    // p = (1 - e^(-k*n/m))^k
    double k = numberOfHashFunctions;
    double n = actualNumberOfElements;
    double m = bitSetSize;

    double p = Math.pow(1 - Math.exp(-k * n / m), k);
    return p;
  }

  /** Get the number of bits set in the filter */
  public int getBitCount() {
    return bitSet.cardinality();
  }

  /** Get the number of actual elements added */
  public int getActualNumberOfElements() {
    return actualNumberOfElements;
  }

  /** Get the expected number of elements */
  public int getExpectedNumberOfElements() {
    return expectedNumberOfElements;
  }

  /** Get the bit set size */
  public int getBitSetSize() {
    return bitSetSize;
  }

  /** Get the number of hash functions */
  public int getNumberOfHashFunctions() {
    return numberOfHashFunctions;
  }

  /** Serialize the bloom filter to bytes */
  public byte[] serialize() {
    ByteBuffer buffer = ByteBuffer.allocate(calculateSerializedSize());

    // Write metadata
    buffer.putInt(bitSetSize);
    buffer.putInt(numberOfHashFunctions);
    buffer.putInt(expectedNumberOfElements);
    buffer.putInt(actualNumberOfElements);

    // Write bit set
    byte[] bitSetBytes = bitSet.toByteArray();
    buffer.putInt(bitSetBytes.length);
    buffer.put(bitSetBytes);

    return buffer.array();
  }

  /** Deserialize bloom filter from bytes */
  public static BloomFilter deserialize(byte[] data) {
    ByteBuffer buffer = ByteBuffer.wrap(data);

    // Read metadata
    int bitSetSize = buffer.getInt();
    int numberOfHashFunctions = buffer.getInt();
    int expectedNumberOfElements = buffer.getInt();
    int actualNumberOfElements = buffer.getInt();

    // Read bit set
    int bitSetBytesLength = buffer.getInt();
    byte[] bitSetBytes = new byte[bitSetBytesLength];
    buffer.get(bitSetBytes);

    BitSet bitSet = BitSet.valueOf(bitSetBytes);

    return new BloomFilter(
        bitSet,
        bitSetSize,
        numberOfHashFunctions,
        expectedNumberOfElements,
        actualNumberOfElements);
  }

  /** Calculate serialized size */
  private int calculateSerializedSize() {
    int size = 4 + 4 + 4 + 4; // metadata
    size += 4; // bitSetBytes length
    size += bitSet.toByteArray().length; // bitSet bytes
    return size;
  }

  /** Merge this bloom filter with another */
  public void merge(BloomFilter other) {
    if (this.bitSetSize != other.bitSetSize) {
      throw new IllegalArgumentException("Cannot merge bloom filters with different bit set sizes");
    }

    if (this.numberOfHashFunctions != other.numberOfHashFunctions) {
      throw new IllegalArgumentException(
          "Cannot merge bloom filters with different hash function counts");
    }

    this.bitSet.or(other.bitSet);
    this.actualNumberOfElements += other.actualNumberOfElements;

    logger.debug("Merged bloom filters: total elements={}", actualNumberOfElements);
  }

  /** Clear the bloom filter */
  public void clear() {
    bitSet.clear();
    actualNumberOfElements = 0;
  }

  @Override
  public String toString() {
    return String.format(
        "BloomFilter{size=%d, hashFunctions=%d, elements=%d/%d, falsePositiveRate=%.4f}",
        bitSetSize,
        numberOfHashFunctions,
        actualNumberOfElements,
        expectedNumberOfElements,
        getCurrentFalsePositiveRate());
  }
}
