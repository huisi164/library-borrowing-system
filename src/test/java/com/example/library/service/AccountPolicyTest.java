package com.example.library.service;

import com.example.library.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AccountPolicyTest {
    @Test void exactLimits() {
        int[] caps = {1,3,5,7,10};
        for (int i = 0; i < caps.length; i++) {
            int score = i+1, cap = caps[i];
            assertEquals(cap,LoanPolicy.limit(score));
            LoanPolicy.checkLoan(score,score,cap-1);
            assertThrows(BusinessException.class,()->LoanPolicy.checkLoan(score,1,cap));
            assertThrows(BusinessException.class,()->LoanPolicy.checkLoan(score,0,0));
        }
        assertThrows(BusinessException.class,()->LoanPolicy.checkLoan(2,3,0));
        assertThrows(BusinessException.class,()->LoanPolicy.limit(0));
        assertThrows(BusinessException.class,()->LoanPolicy.limit(6));
    }

    @Test void renewalBoundaries() {
        for (int i=1;i<=5;i++) {
            int score = i, max = i<3 ? 0 : i==5 ? 2 : 1;
            assertEquals(max,LoanPolicy.renewals(score));
            assertThrows(BusinessException.class,()->LoanPolicy.checkRenewal(score,max,1,false));
            if (max>0) LoanPolicy.checkRenewal(i,max-1,7,false);
        }
        assertThrows(BusinessException.class,()->LoanPolicy.checkRenewal(5,0,0,false));
        assertThrows(BusinessException.class,()->LoanPolicy.checkRenewal(5,0,8,false));
        assertThrows(BusinessException.class,()->LoanPolicy.checkRenewal(5,0,1,true));
    }

    @Test void codeFormat() {
        for (int i=0;i<100;i++)
            assertTrue(LoanPolicy.newCode().matches("(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])[A-Za-z0-9]{10}"));
    }
}
