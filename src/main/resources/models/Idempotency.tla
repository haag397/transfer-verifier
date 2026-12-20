---------------------------- MODULE Idempotency ----------------------------
EXTENDS Naturals
CONSTANTS StableKey, AtomicClaim
VARIABLES workers, claimed, sends
vars == <<workers, claimed, sends>>
Nodes == {1,2}
\* Both workers handle the same customer instruction.
Key(n) == IF StableKey THEN 1 ELSE n
Init == /\ workers = [n \in Nodes |-> "ready"]
        /\ claimed = {}
        /\ sends = 0

Read(n) == /\ workers[n] = "ready"
           /\ workers' = [workers EXCEPT ![n] = IF Key(n) \in claimed THEN "duplicate" ELSE "checked"]
           /\ UNCHANGED <<claimed,sends>>
Claim(n) == /\ workers[n] = "checked"
            /\ workers' = [workers EXCEPT ![n] =
                 IF AtomicClaim /\ Key(n) \in claimed THEN "duplicate" ELSE "owner"]
            /\ claimed' = claimed \cup {Key(n)}
            /\ UNCHANGED sends
Send(n) == /\ workers[n] = "owner"
           /\ sends' = sends + 1
           /\ workers' = [workers EXCEPT ![n] = "sent"]
           /\ UNCHANGED claimed
Crash(n) == /\ workers[n] = "owner"
            /\ workers' = [workers EXCEPT ![n] = "stopped"]
            /\ UNCHANGED <<claimed,sends>>
Next == \E n \in Nodes : Read(n) \/ Claim(n) \/ Send(n) \/ Crash(n)
Spec == Init /\ [][Next]_vars
AtMostOneSend == sends <= 1
=============================================================================
