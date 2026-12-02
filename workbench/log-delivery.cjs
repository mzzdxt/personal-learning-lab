function createLogDelivery(sendBatch, sendEnded, { interval = 24, maxQueue = 2000, batchSize = 200 } = {}) {
  const queue = [];
  let dropped = 0;
  let timer = null;
  let inFlight = null;
  let nextId = 0;
  let ending = null;

  function flush() {
    timer = null;
    if (queue.length) {
      inFlight = ++nextId;
      const lines = queue.splice(0, batchSize);
      sendBatch({ id: inFlight, lines, dropped });
      dropped = 0;
    } else if (ending) {
      const result = ending;
      ending = null;
      sendEnded(result);
    }
  }

  function schedule() {
    if (inFlight === null && timer === null) timer = setTimeout(flush, interval);
  }

  return {
    push(line) {
      if (queue.length === maxQueue) {
        const count = Math.min(batchSize, maxQueue);
        queue.splice(0, count);
        dropped += count;
      }
      queue.push(line);
      schedule();
    },
    acknowledge(id) {
      if (id !== inFlight) return;
      inFlight = null;
      schedule();
    },
    finish(result) {
      ending = result;
      schedule();
    },
    isFinishing: () => ending !== null,
    reset() {
      clearTimeout(timer);
      timer = null;
      inFlight = null;
      ending = null;
      dropped = 0;
      queue.length = 0;
    },
  };
}

module.exports = { createLogDelivery };
