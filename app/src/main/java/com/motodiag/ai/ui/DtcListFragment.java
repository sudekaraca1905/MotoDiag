package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.data.MockDtcRepository;
import com.motodiag.ai.databinding.FragmentDtcListBinding;
import com.motodiag.ai.model.DtcCode;
import com.motodiag.ai.obd.DtcReader;
import com.motodiag.ai.obd.SppConnectionService;

import java.util.ArrayList;
import java.util.List;

public class DtcListFragment extends Fragment {

    private FragmentDtcListBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDtcListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        bindList();
        binding.btnReread.setOnClickListener(v -> reread());
    }

    private void reread() {
        Session session = Session.get();
        SppConnectionService spp = session.getSpp();
        if (spp.isMock()) {
            session.setLastDtcs(MockDtcRepository.sampleCodes());
            session.setDtcRead(true);
            bindList();
            return;
        }
        if (!spp.isConnected()) {
            Toast.makeText(requireContext(), R.string.status_disconnected, Toast.LENGTH_SHORT).show();
            return;
        }
        binding.btnReread.setEnabled(false);
        DtcReader.read(spp, result -> {
            FragmentDtcListBinding b = binding;
            if (b == null) {
                return;
            }
            b.getRoot().post(() -> {
                if (binding == null) {
                    return;
                }
                binding.btnReread.setEnabled(true);
                if (result.ok) {
                    bindList();
                } else {
                    Toast.makeText(requireContext(),
                            getString(R.string.dtc_read_failed, result.error), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void bindList() {
        Session session = Session.get();
        boolean mock = session.getSpp().isMock();
        List<DtcCode> codes = session.getLastDtcs();
        if (codes.isEmpty() && mock && !session.isDtcRead()) {
            codes = MockDtcRepository.sampleCodes();
            session.setLastDtcs(codes);
        }
        List<String> rows = new ArrayList<>();
        for (DtcCode c : codes) {
            rows.add(c.getCode() + " — " + c.getShortDescription());
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, rows);
        binding.listDtc.setAdapter(adapter);
        binding.txtEmpty.setText(session.isDtcRead() && !mock ? R.string.dtc_none : R.string.dtc_empty);
        binding.txtEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);

        final List<DtcCode> finalCodes = codes;
        binding.listDtc.setOnItemClickListener((parent, v, position, id) -> {
            Session.get().setSelectedDtc(finalCodes.get(position));
            Navigation.findNavController(v).navigate(R.id.action_dtc_list_to_detail);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
