package dev.xpotato.mc.strata;

import java.util.*;

/**
 * Integer stage domains on a receiver forest. A node stands for one cross
 * section, or the entire flat surface of a lake. Its table omits impossible
 * heights. A missing child solution invalidates the parent's height.
 */
final class StageTree {
    record Node(int receiver,int maxDrop,Map<Integer,Long> cost) {
        Node {
            if(maxDrop<0 || receiver< -1 || cost.values().stream().anyMatch(c->c<0))
                throw new IllegalArgumentException("invalid stage domain");
            cost=Map.copyOf(cost);
        }
    }
    record Answer(Map<Integer,Integer> stages,long cost) {}
    private static Integer best(TreeMap<Integer,Long> table,int lower,int upper) {
        Integer chosen=null;
        for(var entry:table.subMap(lower,true,upper,true).entrySet()) {
            if(chosen==null || entry.getValue()<table.get(chosen)) chosen=entry.getKey();
        }
        return chosen;
    }
    static Optional<Answer> solve(List<Node> nodes) {
        int n=nodes.size();
        int[] pending=new int[n],order=new int[n];
        var tables=new ArrayList<TreeMap<Integer,Long>>();
        for(Node node:nodes) {
            tables.add(new TreeMap<>(node.cost));
            if(node.receiver>=0) pending[node.receiver]++;
        }
        var queue=new ArrayDeque<Integer>();
        for(int i=0;i<n;i++) if(pending[i]==0) queue.add(i);
        int count=0;
        while(!queue.isEmpty()) {
            int i=queue.remove();
            order[count++]=i;
            var child=nodes.get(i);
            int j=child.receiver;
            if(j<0) continue;
            var it=tables.get(j).entrySet().iterator();
            while(it.hasNext()) {
                var candidate=it.next();
                int y=candidate.getKey();
                var height=best(tables.get(i),y,Math.addExact(y,child.maxDrop));
                if(height==null) it.remove();
                else candidate.setValue(Math.addExact(candidate.getValue(),tables.get(i).get(height)));
            }
            if(--pending[j]==0) queue.add(j);
        }
        if(count!=n) throw new IllegalArgumentException("cycle");
        var stages=new TreeMap<Integer,Integer>();
        long total=0;
        for(int k=n-1;k>=0;k--) {
            int i=order[k];
            var node=nodes.get(i);
            int j=node.receiver;
            int lo=j<0?Integer.MIN_VALUE:stages.get(j);
            int hi=j<0?Integer.MAX_VALUE:Math.addExact(lo,node.maxDrop);
            Integer y=best(tables.get(i),lo,hi);
            if(y==null) return Optional.empty();
            stages.put(i,y);
            if(j<0) total=Math.addExact(total,tables.get(i).get(y));
        }
        return Optional.of(new Answer(Map.copyOf(stages),total));
    }
}
