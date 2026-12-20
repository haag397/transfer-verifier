------------------------------ MODULE Reversal ------------------------------
EXTENDS Naturals
CONSTANT RetryUnknown
VARIABLES bank, attempt, status, observed, sends, credits
vars == <<bank,attempt,status,observed,sends,credits>>
Nodes == {1,2}
\* One successful original and one pending reversal A. Its reply was lost.
\* A known failure is definitive. Either node can fail to obtain an answer.
Init == /\ bank \in {"FAILED","SUCCESS"}
        /\ attempt = "A" /\ status = "PENDING"
        /\ observed = [n \in Nodes |-> "idle"]
        /\ sends = 0 /\ credits = IF bank = "SUCCESS" THEN 1 ELSE 0

Read(n) == /\ attempt = "A" /\ status = "PENDING" /\ observed[n] = "idle"
           /\ \E r \in {bank,"unknown"} : observed' = [observed EXCEPT ![n] = r]
           /\ UNCHANGED <<bank,attempt,status,sends,credits>>

\* Atomic lock, attempt comparison and commit. Only the winner may send B.
Commit(n) ==
    /\ attempt = "A" /\ status = "PENDING"
    /\ observed[n] \in {"SUCCESS","FAILED","unknown"}
    /\ LET retry == observed[n] = "FAILED" \/ (RetryUnknown /\ observed[n] = "unknown")
       IN /\ attempt' = IF retry THEN "B" ELSE attempt
          /\ status' = IF observed[n] = "SUCCESS" THEN "SUCCESS" ELSE status
          /\ observed' = [observed EXCEPT ![n] = IF retry THEN "winner" ELSE "done"]
    /\ UNCHANGED <<bank,sends,credits>>
\* Worst case for double credit: each new bank attempt succeeds.
Send(n) == /\ observed[n] = "winner"
           /\ observed' = [observed EXCEPT ![n] = "sent"]
           /\ sends' = sends + 1 /\ credits' = credits + 1
           /\ UNCHANGED <<bank,attempt,status>>
Next == \E n \in Nodes : Read(n) \/ Commit(n) \/ Send(n)
Spec == Init /\ [][Next]_vars
AtMostOneRetry == sends <= 1
AtMostOneCredit == credits <= 1
=============================================================================
