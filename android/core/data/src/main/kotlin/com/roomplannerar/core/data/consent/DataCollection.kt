package com.roomplannerar.core.data.consent

/**
 * Where the analytics and crash report wrapper attaches (`add-analytics` 3.1, module `core:analytics`): bind another
 * implementation in place of [NoDataCollection]. [ConsentRepository] calls it in the order of ADR-013, section 2.
 * An implementation that does part of the work later must not start collecting after a [suspendIntake] or a
 * [stopAndDelete] that came in between.
 */
interface DataCollection {
    /**
     * Once, at process start, on the main thread: start with a saved consent, and delete what was left when
     * [ConsentRecord.cleanupPending] is set. Call [cleanupDone] when nothing is left; the mark is then dropped.
     */
    fun onProcessStart(
        consent: ConsentRecord,
        cleanupDone: () -> Unit,
    )

    /**
     * The consent has just been saved. With [ConsentRecord.cleanupPending] the crash reports stay off until the
     * cleanup is over.
     */
    fun start(consent: ConsentRecord)

    /** The switch was turned off, the decision is not written yet: take no events and reports from now on. */
    fun suspendIntake()

    /** The withdrawal could not be saved: the previous decision applies again. */
    fun resumeIntake()

    /** The withdrawal is saved: switch the SDKs off, delete what was not sent, reset the instance identifier. */
    fun stopAndDelete()
}

/** There is no provider in the app yet: nothing is collected whatever the decision is. */
object NoDataCollection : DataCollection {
    override fun onProcessStart(
        consent: ConsentRecord,
        cleanupDone: () -> Unit,
    ) = Unit

    override fun start(consent: ConsentRecord) = Unit

    override fun suspendIntake() = Unit

    override fun resumeIntake() = Unit

    override fun stopAndDelete() = Unit
}
