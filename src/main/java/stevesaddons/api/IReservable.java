package stevesaddons.api;

/**
 * A buffered stack that is not held by a slot. Its storage can show the same items more than once, so they have to be
 * taken out before they are handed over.
 */
public interface IReservable {

    /**
     * Takes items out of the storage
     *
     * @param amount how many items to take
     * @return how many items really came out
     */
    int reserve(int amount);

    /**
     * Puts reserved items that were not used back into the storage
     *
     * @param amount how many items to put back
     * @return how many items the storage did not take back
     */
    int release(int amount);
}
