/// The storage providers report a failure at once: with the automatic retries
/// of Riverpod a tap would stay without an answer for a long time.
Duration? noRetry(int retryCount, Object error) => null;
