package com.kkai.mobile;

import java.util.ArrayList;
import java.util.List;

public final class TimelineTest {
    static int checks;
    static void eq(Object actual, Object expected) {
        if (!java.util.Objects.equals(actual, expected)) throw new AssertionError(actual + " != " + expected);
        checks++;
    }
    public static void main(String[] args) {
        Timeline t = new Timeline();
        Timeline.Msg u1 = t.send("first", "", "", "");
        Timeline.Msg a1 = t.reply(u1.id, "answer 1");
        Timeline.Msg u2 = t.send("second", "report.txt", "text/plain", "abc.txt");
        Timeline.Msg a2 = t.reply(u2.id, "answer 2");
        eq(t.context(u1.id).size(), 1);
        eq(t.context(u2.id).size(), 3);
        eq(t.context(u2.id).get(1).id, a1.id);
        eq(t.userTurn(a2.id).id, u2.id);
        t.edit(u1.id, "revised");
        eq(t.context(u1.id).get(0).text, "revised");
        eq(t.reply(u1.id, "new").id, a1.id);
        eq(t.context(u2.id).get(1).text, "new");
        eq(t.last().id, a2.id);
        Timeline.Msg request=t.continueFrom(a1.id,"继续写");
        eq(request.text,"继续写");
        eq(request.continuationId,a1.id);
        eq(request.copy().continuationId,a1.id);
        eq(t.last().id,request.id);
        Timeline.Msg continuation=t.reply(request.id,"新回复");
        eq(a1.text,"new");
        eq(continuation.parent,request.id);
        eq(t.context(request.id).get(3).text,"answer 2");
        eq(t.continueFrom(u1.id,"继续"),null);
        t.withdraw(request.id);
        t.deleteReply(a1.id);
        eq(t.find(u1.id).text, "revised");
        eq(t.find(a1.id), null);
        Timeline.Msg a3 = t.reply(u1.id, "newer");
        eq(t.context(u2.id).get(1).id, a3.id);
        t.withdraw(u1.id);
        eq(t.find(u1.id), null);
        eq(t.find(a3.id), null);
        eq(t.last().id, a2.id);
        eq(t.context(u2.id).get(0).filename, "report.txt");
        eq(t.reply(u1.id, "stale result"), null);
        eq(t.context("missing").size(), 0);
        eq(Timeline.preview("01234567😀🎈尾", 10), "01234567😀🎈…");
        eq(Timeline.preview("刚好十个字", 10), "刚好十个字");
        eq(Timeline.preview("abc\n\n  def", 10), "abc def");
        System.out.println("Timeline: " + checks + " checks passed");
    }
}

