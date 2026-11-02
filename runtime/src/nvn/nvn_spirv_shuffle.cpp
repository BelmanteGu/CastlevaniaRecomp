// OpGroupNonUniformShuffle out of a fragment shader, for the pipelines the driver's compiler crashes on.
//
// The Adreno 735's driver (512.762.30, POCO F6) dereferences a null pointer in libllvm-qgl.so (CreateQGLCShader) compiling
// some pipelines. A run of the debug build named nine of them: seven of the eight fragment shaders use
// OpGroupNonUniformShuffle (the translation of Maxwell's SHFL, an index computed with masks and a clamp), which only 8% of
// the game's fragment shaders do. After a crash the compile worker (nvn_pipeline_graphics.cpp) tries the same pipeline with
// the shader rewritten here, in this order:
//   1. emulated: result = value of lane `index`, as a chain over every lane of OpGroupNonUniformBroadcast (constant lane
//      ids, which SPIR-V 1.3 wants) with a select on index == lane. The same result as the shuffle, no shuffle op;
//   2. identity: result = value (the lane's own). Wrong where the lanes differ, but the pipeline draws instead of
//      being skipped.
// The first that compiles is remembered (pipelines.shuffle) and used from the start next time.
#include <cstring>
#include <map>

#include "nvn_pipeline.h"

namespace nx::nvn {

namespace {

enum : uint32_t {
    OpTypeBool = 20, OpTypeInt = 21, OpTypeFloat = 22, OpConstant = 43, OpFunction = 54, OpSelect = 169, OpIEqual = 170,
    OpCopyObject = 83, OpCapability = 17,
    OpGroupNonUniformBroadcast = 337, OpGroupNonUniformShuffle = 345, CapGroupNonUniformBallot = 64,
};

struct Inst {
    size_t at;
    uint32_t op, len;
};

}  // namespace

bool spirv_has_shuffle(const std::vector<uint32_t>& in) {
    for (size_t i = 5; i < in.size();) {
        const uint32_t op = in[i] & 0xffff, len = in[i] >> 16;
        if (len == 0 || i + len > in.size()) return false;
        if (op == OpGroupNonUniformShuffle) return true;
        i += len;
    }
    return false;
}

// mode 1: emulated with `lanes` broadcasts; mode 2: the value itself. False (out untouched) if the module has no shuffle or
// cannot be rewritten (no 32-bit unsigned or bool type, a shuffle of a non-scalar).
bool rewrite_shuffle(const std::vector<uint32_t>& in, std::vector<uint32_t>& out, int mode, uint32_t lanes) {
    if (in.size() < 5 || (mode != 1 && mode != 2)) return false;
    lanes = lanes < 4 ? 32 : lanes > 128 ? 128 : lanes;
    std::vector<Inst> insts;
    uint32_t u32 = 0, boolean = 0, bound = in[3];
    bool ballot = false, any = false;
    size_t first_function = in.size(), after_capabilities = 0;
    std::map<uint32_t, uint32_t> scalar;  // type ids of OpTypeInt/Float/Bool: the types a Select takes with a scalar condition
    std::map<uint32_t, uint32_t> u32_const;  // value -> id of the existing OpConstant %u32 value
    for (size_t i = 5; i < in.size();) {
        const uint32_t op = in[i] & 0xffff, len = in[i] >> 16;
        if (len == 0 || i + len > in.size()) return false;
        const uint32_t* w = &in[i];
        insts.push_back({i, op, len});
        if (op == OpCapability) {
            ballot |= w[1] == CapGroupNonUniformBallot;
            after_capabilities = i + len;
        } else if (op == OpTypeInt && len == 4 && w[2] == 32 && w[3] == 0) {
            u32 = w[1];
            scalar[w[1]] = 1;
        } else if (op == OpTypeFloat || op == OpTypeInt) {
            scalar[w[1]] = 1;
        } else if (op == OpTypeBool) {
            boolean = w[1];
        } else if (op == OpConstant && len == 4 && u32 && w[1] == u32) {
            u32_const[w[3]] = w[2];
        } else if (op == OpFunction && first_function == in.size()) {
            first_function = i;
        } else if (op == OpGroupNonUniformShuffle) {
            if (len != 6 || !scalar.count(w[1])) return false;  // only scalar results are rewritten
            any = true;
        }
        i += len;
    }
    if (!any || first_function == in.size()) return false;
    if (mode == 1 && (!u32 || !boolean)) return false;

    // Constants for the lane numbers the module does not have yet, before the first function.
    std::vector<uint32_t> globals;
    std::vector<uint32_t> lane_id(lanes);
    if (mode == 1)
        for (uint32_t k = 0; k < lanes; k++) {
            auto c = u32_const.find(k);
            if (c != u32_const.end()) {
                lane_id[k] = c->second;
            } else {
                lane_id[k] = bound++;
                globals.insert(globals.end(), {(4u << 16) | OpConstant, u32, lane_id[k], k});
            }
        }

    out.assign(in.begin(), in.begin() + 5);
    bool capability_added = false;
    for (const Inst& n : insts) {
        const uint32_t* w = &in[n.at];
        if (mode == 1 && !ballot && !capability_added && n.at >= after_capabilities) {
            out.insert(out.end(), {(2u << 16) | OpCapability, CapGroupNonUniformBallot});  // Broadcast needs it
            capability_added = true;
        }
        if (n.at == first_function) out.insert(out.end(), globals.begin(), globals.end());
        if (n.op == OpGroupNonUniformShuffle) {
            // w: type, result, scope, value, index
            const uint32_t type = w[1], result = w[2], scope = w[3], value = w[4], index = w[5];
            if (mode == 2) {
                out.insert(out.end(), {(4u << 16) | OpCopyObject, type, result, value});
            } else {
                uint32_t prev = value;
                for (uint32_t k = 0; k < lanes; k++) {
                    const uint32_t b = bound++, c = bound++;
                    const uint32_t r = k + 1 == lanes ? result : bound++;
                    out.insert(out.end(), {(6u << 16) | OpGroupNonUniformBroadcast, type, b, scope, value, lane_id[k]});
                    out.insert(out.end(), {(5u << 16) | OpIEqual, boolean, c, index, lane_id[k]});
                    out.insert(out.end(), {(6u << 16) | OpSelect, type, r, c, b, prev});
                    prev = r;
                }
            }
            continue;
        }
        out.insert(out.end(), w, w + n.len);
    }
    out[3] = bound;
    return true;
}

}  // namespace nx::nvn
